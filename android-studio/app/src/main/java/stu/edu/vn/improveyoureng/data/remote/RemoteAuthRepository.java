package stu.edu.vn.improveyoureng.data.remote;

import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;

public final class RemoteAuthRepository implements AuthRepository {
    private final ApiClient http;
    private final SessionStore store;
    private final LearningCache learningCache;
    private final ConnectivityManager connectivity;
    // Protected requests share one queue, so concurrent callers cannot rotate the same token twice.
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile long generation;
    private final Runnable accountChanged;
    private volatile AuthSession session;
    public RemoteAuthRepository(String url,SessionStore store,Runnable accountChanged) {
        this(url, store, accountChanged, null, null);
    }

    public RemoteAuthRepository(String url, SessionStore store, Runnable accountChanged,
                                ConnectivityManager connectivity, File learningDirectory) {
        this.connectivity = connectivity;
        learningCache = learningDirectory == null ? null : new LearningCache(learningDirectory, url);
        this.http=new ApiClient(url);this.store=store;this.accountChanged=accountChanged;session=store.read();
    }
    @Override public boolean hasSession() { return session!=null; }
    public long currentUserId() {
        AuthSession current = session;
        return current == null ? -1 : current.user.id;
    }
    @Override public TopicRepository.Request register(String name,String email,String password,Callback<Void> callback) {
        return request(generation,() -> {
            requireNetwork();
            http.call("POST","/auth/register",new JSONObject().put("displayName",name).put("email",email).put("password",password),null);
            return null;
        },callback);
    }
    @Override public TopicRepository.Request login(String email,String password,Callback<UserProfile> callback) {
        long gen;
        synchronized (this) {
            gen = ++generation;
            if (session != null) clear();
        }
        return request(gen,() -> {
            requireNetwork();
            AuthSession fresh=AuthJson.session(http.call("POST","/auth/login",new JSONObject().put("email",email).put("password",password),null));
            save(fresh,gen);notifyAccountChanged(gen);return fresh.user;
        },callback);
    }
    <T> TopicRepository.Request postGuest(String path, JSONObject body, ContentResponse<T> read, Callback<T> callback) {
        return request(generation, () -> {
            requireNetwork();
            return read.read(http.content("POST", path, body, null));
        }, callback);
    }

    @Override public TopicRepository.Request restore(Callback<UserProfile> callback) {
        long gen=generation;
        return protectedRequest(gen, () -> readProfile(gen, "GET", null), callback);
    }

    boolean canPrefetchLearning(long owner) {
        return learningCache != null && owner > 0 && owner == currentUserId()
                && (connectivity == null || DeviceNetwork.isConnected(connectivity));
    }

    private void requireNetwork() throws ApiClient.Failure {
        if (connectivity != null && !DeviceNetwork.isConnected(connectivity)) {
            throw ApiClient.networkFailure();
        }
    }

    @Override public TopicRepository.Request updateProfile(long owner, String displayName, byte[] avatarJpeg,
                                                           Callback<UserProfile> callback) {
        long gen = generation;
        return protectedRequest(gen, () -> {
            requireProfileOwner(owner);
            JSONObject body = new JSONObject().put("displayName", displayName);
            if (avatarJpeg != null) body.put("avatarJpeg", Base64.encodeToString(avatarJpeg, Base64.NO_WRAP));
            return readProfile(gen, "PATCH", body);
        }, callback);
    }

    @Override public TopicRepository.Request loadAvatar(long owner, Callback<byte[]> callback) {
        long gen = generation;
        return protectedRequest(gen, () -> {
            requireProfileOwner(owner);
            JSONObject response = authorized(gen, access -> http.call("GET", "/me/avatar", null, access));
            return Base64.decode(response.getString("jpeg"), Base64.DEFAULT);
        }, callback);
    }

    private void requireProfileOwner(long owner) throws ApiClient.Failure {
        if (owner <= 0 || currentUserId() != owner) {
            throw new ApiClient.Failure(0, new ApiError("AUTH_REQUIRED", "Hãy đăng nhập lại để mở hồ sơ."));
        }
    }

    private UserProfile readProfile(long gen, String method, JSONObject body) throws Exception {
        UserProfile user = AuthJson.profile(authorized(gen, access -> http.call(method, "/me", body, access)));
        AuthSession current = session;
        if (current == null || user.id != current.user.id) throw expired();
        save(new AuthSession(current.accessToken, current.expiresAt, current.refreshToken,
                current.refreshExpiresAt, user), gen);
        return user;
    }

    @Override public TopicRepository.Request changePassword(String currentPassword, String newPassword,
                                                             Callback<Void> callback) {
        long gen = generation;
        return protectedRequest(gen, () -> {
            JSONObject body = new JSONObject().put("currentPassword", currentPassword)
                    .put("newPassword", newPassword);
            authorized(gen, access -> http.call("PATCH", "/me/password", body, access));
            synchronized (this) {
                checkGeneration(gen);
                clear();
            }
            return null;
        }, callback, true);
    }

    interface ContentCall {
        ApiClient.Response send(String method, String path) throws Exception;
    }
    interface ContentWork<T> {
        T run(ContentCall call) throws Exception;
    }
    <T> TopicRepository.Request content(ContentWork<List<T>> work, TopicRepository.Callback<T> callback) {
        return contentValue(work, new Callback<List<T>>() {
            @Override public void onSuccess(List<T> value) { callback.onSuccess(value); }
            @Override public void onError(ApiError error) { callback.onError(error); }
        });
    }

    <T> TopicRepository.Request contentValue(ContentWork<T> work, Callback<T> callback) {
        long gen = generation;
        return protectedRequest(gen, () -> work.run((method, path) ->
                authorized(gen, access -> http.content(method, path, access))), callback);
    }

    interface ContentResponse<T> {
        T read(ApiClient.Response response) throws Exception;
    }

    <T> TopicRepository.Request learning(String path, ContentResponse<T> parser, Callback<T> callback) {
        long gen = generation;
        return protectedRequest(gen, () -> {
            long owner = currentUserId();
            ApiClient.Response response;
            try {
                response = authorized(gen, access -> http.content("GET", path, access));
            } catch (ApiClient.Failure error) {
                if (learningCache == null || owner <= 0 || !"NETWORK_ERROR".equals(error.error.code)) throw error;
                checkGeneration(gen);
                try {
                    return parser.read(learningCache.read(owner, path));
                } catch (IOException | ApiClient.Failure unavailable) {
                    throw error;
                }
            }
            T result = parser.read(response);
            if (learningCache != null && owner > 0) learningCache.write(owner, path, response);
            return result;
        }, callback);
    }

    <T> TopicRepository.Request postContent(long owner, String path, JSONObject body,
                                            ContentResponse<T> reader, Callback<T> callback) {
        return postContent(owner, path, body, () -> true, reader, callback);
    }

    <T> TopicRepository.Request postContent(long owner, String path, JSONObject body,
                                            BooleanSupplier canSend, ContentResponse<T> reader, Callback<T> callback) {
        return accountContent(owner, "POST", path, body, canSend, reader, callback);
    }

    <T> TopicRepository.Request accountContent(long owner, String method, String path, JSONObject body,
                                               BooleanSupplier canSend, ContentResponse<T> reader, Callback<T> callback) {
        long gen = generation;
        return protectedRequest(gen, () -> {
            if (currentUserId() != owner) throw new ApiClient.Failure(0,
                    new ApiError("AUTH_REQUIRED", "Hãy đăng nhập bằng tài khoản đã làm bài."));
            if (!canSend.getAsBoolean()) throw ApiClient.networkFailure();
            return reader.read(authorized(gen, access -> {
                if (!canSend.getAsBoolean()) throw ApiClient.networkFailure();
                return http.content(method, path, body, access);
            }));
        }, callback);
    }

    private interface BearerCall<T> { T send(String access) throws ApiClient.Failure; }

    private <T> T authorized(long gen, BearerCall<T> call) throws Exception {
        checkGeneration(gen);
        AuthSession current = session;
        long now = System.currentTimeMillis();
        if (current == null || (current.expiresAt <= now && current.refreshExpiresAt <= now)) {
            throw expired();
        }
        requireNetwork();
        current = access(current, gen, true);
        checkGeneration(gen);
        try {
            return call.send(current.accessToken);
        } catch (ApiClient.Failure ex) {
            if (ex.status != 401) throw ex;
            checkGeneration(gen);
            current = refresh(current, gen, true);
            checkGeneration(gen);
            return call.send(current.accessToken);
        }
    }

    private <T> TopicRepository.Request protectedRequest(long gen, Work<T> work, Callback<T> callback) {
        return protectedRequest(gen, work, callback, false);
    }

    private <T> TopicRepository.Request protectedRequest(long gen, Work<T> work, Callback<T> callback,
                                                        boolean sessionEndedOnSuccess) {
        return request(gen, false, () -> {
            try {
                return work.run();
            } catch (ApiClient.Failure ex) {
                if (ex.status != 401) throw ex;
                invalidate(gen);
                throw expired();
            }
        }, callback, sessionEndedOnSuccess);
    }

    @Override public TopicRepository.Request logout(Callback<String> callback) {
        AuthSession old;
        long gen;
        synchronized (this) {
            old = session;
            gen = ++generation;
            clear();
        }
        notifyAccountChanged(gen);
        // Revoke the captured session before a queued login, even if the UI has moved on.
        return request(gen,true,() -> {
            if(old==null) return "Đã đăng xuất.";
            try {
                AuthSession current=access(old,gen,false);
                http.call("POST","/auth/logout",null,current.accessToken);
                return "Đã đăng xuất khỏi toàn bộ phiên.";
            } catch(Exception ex) {
                return "Đã đăng xuất trên thiết bị. Chưa xác nhận thu hồi phiên máy chủ; phiên khác có thể còn hạn đến 30 ngày.";
            }
        },callback);
    }
    private AuthSession access(AuthSession value,long gen,boolean persist) throws Exception {
        return value.expiresAt<=System.currentTimeMillis()+15000?refresh(value,gen,persist):value;
    }
    private AuthSession refresh(AuthSession value,long gen,boolean persist) throws Exception {
        if(value.refreshExpiresAt<=System.currentTimeMillis()) throw expired();
        AuthSession fresh=AuthJson.session(http.call("POST","/auth/refresh",new JSONObject().put("refreshToken",value.refreshToken),null));
        if(fresh.user.id!=value.user.id) throw expired();
        if(persist) save(fresh,gen);
        return fresh;
    }
    private void checkGeneration(long gen) {
        if (gen != generation) throw new IllegalStateException("Superseded session");
    }
    private synchronized void invalidate(long gen) {
        if (gen == generation && session != null) {
            clear();
            notifyAccountChanged(gen);
        }
    }
    private void notifyAccountChanged(long gen) {
        main.post(() -> { if (gen == generation) accountChanged.run(); });
    }
    private synchronized void save(AuthSession value,long gen) throws Exception {
        checkGeneration(gen);
        store.write(value);session=value;
    }
    private synchronized void clear() { store.clear();session=null; }
    private ApiClient.Failure expired() { return new ApiClient.Failure(401,new ApiError("AUTH_REQUIRED","Phiên đã hết hạn. Vui lòng đăng nhập lại.")); }
    private interface Work<T> { T run() throws Exception; }
    private <T> TopicRepository.Request request(long gen,Work<T> work,Callback<T> callback) {
        return request(gen, false, work, callback);
    }
    private <T> TopicRepository.Request request(long gen, boolean finishLogout, Work<T> work, Callback<T> callback) {
        return request(gen, finishLogout, work, callback, false);
    }

    private <T> TopicRepository.Request request(long gen, boolean finishLogout, Work<T> work,
                                                Callback<T> callback, boolean sessionEndedOnSuccess) {
        AtomicBoolean cancelled=new AtomicBoolean();
        worker.execute(() -> {
            if(!finishLogout && gen!=generation) return;
            try {
                T value = work.run();
                main.post(() -> {
                    if (gen != generation) return;
                    if (!cancelled.get()) callback.onSuccess(value);
                    if (sessionEndedOnSuccess) notifyAccountChanged(gen);
                });
            } catch(Exception ex) {
                ApiError error=ex instanceof ApiClient.Failure?((ApiClient.Failure)ex).error:
                        new ApiError("SESSION_ERROR","Không lưu hoặc đọc được phiên. Vui lòng thử lại.");
                main.post(() -> { if(!cancelled.get() && gen==generation) callback.onError(error); });
            }
        });
        return () -> cancelled.set(true);
    }
}
