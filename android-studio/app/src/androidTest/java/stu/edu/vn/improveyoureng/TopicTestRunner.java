package stu.edu.vn.improveyoureng;

import android.app.Application;
import android.content.Context;
import androidx.test.runner.AndroidJUnitRunner;

public final class TopicTestRunner extends AndroidJUnitRunner {
    @Override public Application newApplication(ClassLoader loader, String name, Context context)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        return super.newApplication(loader, TestTopicApplication.class.getName(), context);
    }
}
