package stu.edu.vn.improveyoureng.data.remote;

import android.util.AtomicFile;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

final class LearningCache {
    private final File root;

    LearningCache(File directory, String server) {
        root = new File(directory, "learning/" + key(server));
    }

    ApiClient.Response read(long owner, String path) throws IOException {
        var file = new AtomicFile(new File(new File(root, Long.toString(owner)), key(path)));
        return new ApiClient.Response(200, new String(file.readFully(), StandardCharsets.UTF_8));
    }

    void write(long owner, String path, ApiClient.Response response) {
        File folder = new File(root, Long.toString(owner));
        var file = new AtomicFile(new File(folder, key(path)));
        FileOutputStream output = null;
        try {
            output = file.startWrite();
            output.write(response.text.getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException error) {
            file.failWrite(output);
            Log.w("LearningCache", "Không lưu được nội dung học");
        }
    }

    private static String key(String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
