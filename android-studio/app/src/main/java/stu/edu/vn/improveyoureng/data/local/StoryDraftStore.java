package stu.edu.vn.improveyoureng.data.local;

import android.util.AtomicFile;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.Story;

public final class StoryDraftStore {
    private final AtomicFile file;

    public StoryDraftStore(File noBackup, String server, long owner, long topic, long story, Story.Mode mode) {
        UUID endpoint = UUID.nameUUIDFromBytes(server.getBytes(StandardCharsets.UTF_8));
        file = new AtomicFile(new File(noBackup,
                "story-drafts/" + endpoint + "/" + owner + "/" + topic + "/" + story + "-" + mode + ".json"));
    }

    public JSONObject read() throws IOException, JSONException {
        try {
            return new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
        } catch (java.io.FileNotFoundException missing) {
            if (file.getBaseFile().exists()) throw missing;
            return new JSONObject();
        }
    }

    public void write(JSONObject state) throws IOException {
        byte[] bytes = state.toString().getBytes(StandardCharsets.UTF_8);
        var output = file.startWrite();
        try {
            output.write(bytes);
            file.finishWrite(output);
        } catch (IOException | RuntimeException failure) {
            file.failWrite(output);
            throw failure;
        }
        if (!java.util.Arrays.equals(bytes, file.readFully())) throw new IOException("Story draft commit failed");
    }
}
