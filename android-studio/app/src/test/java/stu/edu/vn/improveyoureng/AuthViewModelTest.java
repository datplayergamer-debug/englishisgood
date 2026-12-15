package stu.edu.vn.improveyoureng;

import androidx.arch.core.executor.*;
import androidx.lifecycle.ViewModelStore;
import org.junit.*;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;
import stu.edu.vn.improveyoureng.ui.auth.AuthViewModel;
import static org.junit.Assert.*;

public class AuthViewModelTest {
    private FakeAuth repo;
    private AuthViewModel model;
    @Before public void setup() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            public void executeOnDiskIO(Runnable task) { task.run(); }
            public void postToMainThread(Runnable task) { task.run(); }
            public boolean isMainThread() { return true; }
        });
        repo=new FakeAuth();model=new AuthViewModel(repo);
    }
    @After public void reset() { ArchTaskExecutor.getInstance().setDelegate(null); }
    @Test public void registrationEndsAtLoginAndNeverCreatesSession() {
        model.show(AuthViewModel.Screen.REGISTER);
        model.submit(true," Tên "," new@example.test ","correct-password","correct-password");
        model.submit(true,"Tên","new@example.test","correct-password","correct-password");
        assertEquals(1,repo.registerCalls);assertTrue(model.getState().getValue().busy);
        repo.register.onSuccess(null);
        assertEquals(AuthViewModel.Screen.LOGIN,model.getState().getValue().screen);
        assertFalse(model.getState().getValue().authorized);assertFalse(repo.hasSession());assertEquals(0,repo.loginCalls);
        assertEquals("new@example.test",model.email);
    }
    @Test public void invalidInputNeverCallsNetwork() {
        model.show(AuthViewModel.Screen.REGISTER);
        model.submit(true,"Tên","a@example.test","correct-password","mismatch");
        assertTrue(model.getState().getValue().error);assertEquals(0,repo.registerCalls);
        model.submit(true,"Tên","a@example.test","ấ".repeat(25),"ấ".repeat(25));
        assertEquals(0,repo.registerCalls);
    }
    @Test public void onlySuccessfulLoginAuthorizesAndBusyBlocksDuplicate() {
        model.show(AuthViewModel.Screen.LOGIN);model.submit(false,"","a@example.test","correct-password","");
        model.submit(false,"","a@example.test","correct-password","");assertEquals(1,repo.loginCalls);
        repo.login.onError(new ApiError("INVALID_CREDENTIALS","Sai thông tin"));assertFalse(model.getState().getValue().authorized);
        model.submit(false,"","a@example.test","correct-password","");repo.login.onSuccess(user());assertTrue(model.getState().getValue().authorized);
    }
    @Test public void reopeningWithoutNetworkUsesSavedSession() {
        repo.session = true;
        model.start();
        repo.restore.onError(new ApiError("NETWORK_ERROR", "Mất mạng"));
        assertTrue(model.getState().getValue().authorized);
        assertTrue(repo.hasSession());
        assertEquals(0, repo.loginCalls);
    }
    @Test public void restoreRetriesServerErrorAndRejectsInvalidSession() {
        repo.session = true;
        model.start();
        repo.restore.onError(new ApiError("SERVICE_UNAVAILABLE", "Máy chủ bận"));
        assertTrue(model.getState().getValue().retry);
        model.restore();
        repo.restore.onError(new ApiError("AUTH_REQUIRED", "Hết phiên"));
        assertEquals(AuthViewModel.Screen.LOGIN, model.getState().getValue().screen);
        assertFalse(model.getState().getValue().retry);
        assertFalse(model.getState().getValue().authorized);
    }
    @Test public void clearingViewModelCancelsPendingCallback() {
        ViewModelStore store=new ViewModelStore();store.put("auth",model);
        model.show(AuthViewModel.Screen.LOGIN);model.submit(false,"","a@example.test","correct-password","");store.clear();assertTrue(repo.cancelled);
    }
    private static UserProfile user() { return new UserProfile(1,"a@example.test","Tên",null,"USER"); }
    static class FakeAuth implements AuthRepository {
        Callback<Void> register;Callback<UserProfile> login,restore;
        int registerCalls,loginCalls;boolean session,cancelled;
        public boolean hasSession() { return session; }
        public TopicRepository.Request register(String n,String e,String p,Callback<Void> cb) { registerCalls++;register=cb;return () -> cancelled=true; }
        public TopicRepository.Request login(String e,String p,Callback<UserProfile> cb) { loginCalls++;login=cb;return () -> cancelled=true; }
        public TopicRepository.Request restore(Callback<UserProfile> cb) { restore=cb;return () -> cancelled=true; }
        public TopicRepository.Request updateProfile(long owner, String name, byte[] photo, Callback<UserProfile> cb) {
            throw new UnsupportedOperationException();
        }
        public TopicRepository.Request loadAvatar(long owner, Callback<byte[]> cb) {
            throw new AssertionError("Avatar loading is not part of this test");
        }
        public TopicRepository.Request changePassword(String current, String replacement, Callback<Void> cb) {
            throw new UnsupportedOperationException();
        }
        public TopicRepository.Request logout(Callback<String> cb) { session=false;cb.onSuccess("Đã đăng xuất");return () -> {}; }
    }
}
