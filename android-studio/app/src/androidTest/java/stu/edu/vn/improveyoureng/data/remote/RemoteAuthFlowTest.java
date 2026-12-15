package stu.edu.vn.improveyoureng.data.remote;

import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Function;
import java.io.*;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.*;
import stu.edu.vn.improveyoureng.BuildConfig;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import static org.junit.Assert.*;

public class RemoteAuthFlowTest {
    @Test public void realRegisterLoginRefreshQueueAndLogout() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("realAuth")));
        MemoryStore store=new MemoryStore();
        RemoteAuthRepository auth=new RemoteAuthRepository(BuildConfig.API_BASE_URL,store,() -> {});
        String email="auth-device-"+UUID.randomUUID()+"@example.test", password="device-test-password-123";
        RemoteAuthFlowTest.<Void>await(cb -> auth.register("Thiết bị kiểm thử",email,password,cb));assertFalse(auth.hasSession());
        UserProfile profile=await(cb -> auth.login(email,password,cb));assertEquals(email,profile.email);
        AuthSession first=store.value;
        // Force only the client's expiry metadata; the refresh request still uses the real Backend/MySQL.
        store.value=new AuthSession(first.accessToken,System.currentTimeMillis()-1,first.refreshToken,first.refreshExpiresAt,first.user);
        RemoteAuthRepository restored=new RemoteAuthRepository(BuildConfig.API_BASE_URL,store,() -> {});
        CountDownLatch done=new CountDownLatch(2);AtomicInteger success=new AtomicInteger();AtomicReference<ApiError> failure=new AtomicReference<>();
        AuthRepository.Callback<UserProfile> callback=new AuthRepository.Callback<UserProfile>() {
            public void onSuccess(UserProfile user) { success.incrementAndGet();done.countDown(); }
            public void onError(ApiError error) { failure.set(error);done.countDown(); }
        };
        restored.restore(callback);restored.restore(callback);
        assertTrue(done.await(30,TimeUnit.SECONDS));assertNull(failure.get());assertEquals(2,success.get());
        assertFalse(first.refreshToken.equals(store.value.refreshToken));assertTrue(store.value.expiresAt>System.currentTimeMillis());
        RemoteAuthRepository offline=new RemoteAuthRepository("http://10.0.2.2:1/api/v1",store,() -> {});
        CountDownLatch failed=new CountDownLatch(1);
        offline.restore(new AuthRepository.Callback<UserProfile>() {
            public void onSuccess(UserProfile user) { failed.countDown(); }
            public void onError(ApiError error) { failure.set(error);failed.countDown(); }
        });
        assertTrue(failed.await(20,TimeUnit.SECONDS));assertNotNull(failure.get());assertEquals("NETWORK_ERROR",failure.get().code);assertTrue(offline.hasSession());
        String activeRefresh=store.value.refreshToken;
        String notice=await(restored::logout);assertFalse(restored.hasSession());assertTrue(notice.contains("toàn bộ phiên"));
        try { new ApiClient(BuildConfig.API_BASE_URL).call("POST","/auth/refresh",new JSONObject().put("refreshToken",activeRefresh),null);fail("Revoked token accepted"); }
        catch(ApiClient.Failure ex) { assertEquals(401,ex.status); }
        File directory=new File(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir",new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null),"evidence").getAbsolutePath()));directory.mkdirs();
        try(FileWriter out=new FileWriter(new File(directory,"auth-real-summary.json"))) {
            out.write(new JSONObject().put("email",email).put("registerIssuedNoSession",true).put("concurrentRestoreSuccesses",success.get())
                    .put("refreshRotated",true).put("networkFailureKeptSession",true).put("logoutRevokedRefresh",true).toString(2));
        }
    }
    static <T> T await(Function<AuthRepository.Callback<T>,TopicRepository.Request> start) throws Exception {
        CountDownLatch done=new CountDownLatch(1);AtomicReference<T> result=new AtomicReference<>();AtomicReference<ApiError> failure=new AtomicReference<>();
        start.apply(new AuthRepository.Callback<T>() {
            public void onSuccess(T value) { result.set(value);done.countDown(); }
            public void onError(ApiError error) { failure.set(error);done.countDown(); }
        });
        assertTrue("Auth request timed out",done.await(30,TimeUnit.SECONDS));
        assertTrue(failure.get()==null?"":"Auth error: "+failure.get().code,failure.get()==null);
        return result.get();
    }
    static final class MemoryStore implements SessionStore {
        volatile AuthSession value;
        public AuthSession read() { return value; }
        public void write(AuthSession session) { value=session; }
        public void clear() { value=null; }
    }
}
