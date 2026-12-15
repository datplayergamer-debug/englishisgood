package stu.edu.vn.improveyoureng.ui.auth;

import android.app.*;
import android.os.Bundle;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.repository.*;

public final class SessionGuard implements Application.ActivityLifecycleCallbacks {
    private final TopicApplication app;
    private final WeakHashMap<Activity,TopicRepository.Request> requests=new WeakHashMap<>();
    private WeakReference<Activity> foreground = new WeakReference<>(null);
    public SessionGuard(TopicApplication app) { this.app=app; }
    @Override public void onActivityResumed(Activity activity) {
        if(activity instanceof AuthActivity || activity instanceof PasswordResetActivity || !app.enforceAuthentication())return;
        foreground = new WeakReference<>(activity);
        AuthRepository auth=app.getAuthRepository();
        if(!auth.hasSession()) { returnToLogin(activity);return; }
        WeakReference<Activity> target=new WeakReference<>(activity);
        requests.put(activity,auth.restore(new AuthRepository.Callback<UserProfile>() {
            public void onSuccess(UserProfile user) {}
            public void onError(ApiError error) {
                Activity current=target.get();
                if("AUTH_REQUIRED".equals(error.code)) returnToLogin(current);
            }
        }));
    }
    public void onSessionChanged() {
        if (app.enforceAuthentication() && !app.getAuthRepository().hasSession()) returnToLogin(foreground.get());
    }
    private void returnToLogin(Activity activity) {
        if (activity == null || foreground.get() != activity || activity.isFinishing()) return;
        foreground.clear();
        activity.startActivity(AuthActivity.expired(activity));
        activity.finish();
    }
    @Override public void onActivityPaused(Activity activity) {
        if (foreground.get() == activity) foreground.clear();
        TopicRepository.Request request=requests.remove(activity);if(request!=null)request.cancel();
    }
    @Override public void onActivityCreated(Activity a,Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) { onActivityPaused(a); }
}
