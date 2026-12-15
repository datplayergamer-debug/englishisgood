package stu.edu.vn.improveyoureng.ui.auth;

import androidx.annotation.NonNull;
import androidx.lifecycle.*;
import java.nio.charset.StandardCharsets;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;

public final class AuthViewModel extends ViewModel {
    public enum Screen { WELCOME, LOGIN, REGISTER }
    public static final class State {
        public final Screen screen;
        public final boolean busy, retry, authorized;
        public final String message;
        public final boolean error;
        State(Screen screen,boolean busy,boolean retry,boolean authorized,String message,boolean error) {
            this.screen=screen;this.busy=busy;this.retry=retry;this.authorized=authorized;this.message=message;this.error=error;
        }
    }
    private final AuthRepository repository;
    private final MutableLiveData<State> state=new MutableLiveData<>(new State(Screen.WELCOME,false,false,false,"",false));
    private TopicRepository.Request request;
    private boolean initialized;
    public String email="", name="";
    public AuthViewModel(AuthRepository repository) { this.repository=repository; }
    public LiveData<State> getState() { return state; }
    public void start() { if(initialized)return;initialized=true;if(repository.hasSession())restore(); }
    public void show(Screen screen) {
        if(state.getValue().busy)return;
        state.setValue(new State(screen,false,false,false,"",false));
    }
    public void submit(boolean register,String displayName,String email,String password,String confirmation) {
        if(state.getValue().busy)return;
        this.email=email.trim();this.name=displayName.trim();
        if(this.email.isEmpty() || this.email.length()>255 || !this.email.matches("[^\\s@]+@[^\\s@]+")) { error("Vui lòng nhập email hợp lệ.");return; }
        if(register && (name.isEmpty()||name.length()>100)) { error("Tên hiển thị cần từ 1 đến 100 ký tự.");return; }
        if(password.isEmpty() || (register && password.length()<12) || password.getBytes(StandardCharsets.UTF_8).length>72) {
            error("Mật khẩu đăng ký cần ít nhất 12 ký tự, tối đa 72 byte UTF-8.");return;
        }
        if(register && !password.equals(confirmation)) { error("Mật khẩu nhập lại chưa khớp.");return; }
        busy();
        if(register) request=repository.register(name,this.email,password,new AuthRepository.Callback<Void>() {
            @Override public void onSuccess(Void ignored) { state.setValue(new State(Screen.LOGIN,false,false,false,"Đăng ký thành công. Vui lòng đăng nhập.",false)); }
            @Override public void onError(ApiError value) { error(value.message); }
        });
        else request=repository.login(this.email,password,new AuthRepository.Callback<UserProfile>() {
            @Override public void onSuccess(UserProfile user) { authorized(); }
            @Override public void onError(ApiError value) {
                error("NETWORK_ERROR".equals(value.code)
                        ? "Cần kết nối mạng để đăng nhập. Hãy bật Wi-Fi hoặc dữ liệu di động rồi thử lại."
                        : value.message);
            }
        });
    }
    public void restore() {
        if(state.getValue().busy)return;busy();
        request=repository.restore(new AuthRepository.Callback<UserProfile>() {
            @Override public void onSuccess(UserProfile user) { authorized(); }
            @Override public void onError(ApiError value) {
                if ("NETWORK_ERROR".equals(value.code) && repository.hasSession()) {
                    authorized();
                    return;
                }
                boolean retry=!"AUTH_REQUIRED".equals(value.code);
                state.setValue(new State(retry ? Screen.WELCOME : Screen.LOGIN,false,retry,false,value.message,true));
            }
        });
    }
    public void notice(String message) {
        State old=state.getValue();
        if(!old.busy) state.setValue(new State(old.screen,false,old.retry,false,message,false));
    }
    private void busy() { State old=state.getValue();state.setValue(new State(old.screen,true,false,false,"Đang xử lý…",false)); }
    private void authorized() { State old=state.getValue();state.setValue(new State(old.screen,false,false,true,"",false)); }
    private void error(String message) { State old=state.getValue();state.setValue(new State(old.screen,false,false,false,message,true)); }
    @Override protected void onCleared() { if(request!=null)request.cancel(); }
    public static ViewModelProvider.Factory factory(AuthRepository repository) {
        return new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> type) {
                if(!type.isAssignableFrom(AuthViewModel.class))throw new IllegalArgumentException("ViewModel không hỗ trợ");
                return type.cast(new AuthViewModel(repository));
            }
        };
    }
}
