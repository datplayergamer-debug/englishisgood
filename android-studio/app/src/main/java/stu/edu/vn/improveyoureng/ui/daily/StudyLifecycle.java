package stu.edu.vn.improveyoureng.ui.daily;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.LongSupplier;
import stu.edu.vn.improveyoureng.ui.flashcard.FlashcardActivity;
import stu.edu.vn.improveyoureng.ui.quiz.QuizActivity;
import stu.edu.vn.improveyoureng.ui.story.StoryExerciseActivity;
import stu.edu.vn.improveyoureng.ui.story.StoryReadActivity;

public final class StudyLifecycle implements Application.ActivityLifecycleCallbacks {
    private final StudyTimeTracker tracker;
    private final LongSupplier owner;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Activity> started = Collections.newSetFromMap(new IdentityHashMap<>());
    private Activity studying;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (studying == null) return;
            tracker.tick(owner.getAsLong());
            main.postDelayed(this, 250);
        }
    };

    public StudyLifecycle(StudyTimeTracker tracker, LongSupplier owner) {
        this.tracker = tracker;
        this.owner = owner;
    }

    public void interaction(Activity activity) {
        if (studying == activity) tracker.interaction(owner.getAsLong());
    }

    public void clear() {
        studying = null;
        main.removeCallbacks(tick);
        tracker.stop();
    }

    @Override public void onActivityStarted(Activity activity) { started.add(activity); }

    @Override public void onActivityResumed(Activity activity) {
        String flow = flow(activity);
        main.removeCallbacks(tick);
        tracker.resume(owner.getAsLong(), flow);
        studying = flow == null ? null : activity;
        if (studying != null) main.post(tick);
    }

    @Override public void onActivityPaused(Activity activity) {
        if (studying != activity) return;
        studying = null;
        main.removeCallbacks(tick);
        tracker.pause();
    }

    @Override public void onActivityStopped(Activity activity) {
        started.remove(activity);
        if (started.isEmpty() && !activity.isChangingConfigurations()) clear();
    }

    private static String flow(Activity activity) {
        var intent = activity.getIntent();
        if (activity instanceof FlashcardActivity) return "flashcard:" + intent.getLongExtra("topicId", -1);
        if (activity instanceof QuizActivity) return "quiz:" + intent.getLongExtra("quizVersion", -1);
        if (activity instanceof StoryReadActivity || activity instanceof StoryExerciseActivity) {
            return "story-topic:" + intent.getLongExtra("topic", -1);
        }
        return null;
    }

    @Override public void onActivityCreated(Activity activity, Bundle state) {}
    @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
    @Override public void onActivityDestroyed(Activity activity) {}
}
