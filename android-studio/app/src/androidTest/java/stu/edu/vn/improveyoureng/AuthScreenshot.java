package stu.edu.vn.improveyoureng;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.*;
import android.view.PixelCopy;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.*;
import static org.junit.Assert.*;

final class AuthScreenshot {
    static File directory(TopicApplication app) {
        File directory=new File(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir",
                new File(app.getExternalFilesDir(null),"evidence").getAbsolutePath()));
        directory.mkdirs();return directory;
    }
    static void captureDisplay(TopicApplication app, String name) throws IOException {
        var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        var image = automation.takeScreenshot();
        assertNotNull(image);
        try (var out = new FileOutputStream(new File(directory(app), name + ".png"))) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, out));
        } finally {
            image.recycle();
        }
    }
    static void capture(TopicApplication app,String name) {
        AtomicReference<Bitmap> bitmap=new AtomicReference<>();AtomicInteger result=new AtomicInteger(-1);CountDownLatch copied=new CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Activity activity=ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
            Bitmap image=Bitmap.createBitmap(activity.getWindow().getDecorView().getWidth(),activity.getWindow().getDecorView().getHeight(),Bitmap.Config.ARGB_8888);
            bitmap.set(image);
            PixelCopy.request(activity.getWindow(),image,value -> { result.set(value);copied.countDown(); },new Handler(Looper.getMainLooper()));
        });
        try {
            assertTrue("Window copy timed out",copied.await(8,TimeUnit.SECONDS));assertEquals(PixelCopy.SUCCESS,result.get());
            try(FileOutputStream out=new FileOutputStream(new File(directory(app),name+".png"))) { assertTrue(bitmap.get().compress(Bitmap.CompressFormat.PNG,100,out)); }
        } catch(Exception ex) { throw new AssertionError(ex); }
        finally { if(bitmap.get()!=null && copied.getCount()==0)bitmap.get().recycle(); }
    }
}
