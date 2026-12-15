package stu.edu.vn.improveyoureng.data.local;

import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import org.json.JSONException;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import stu.edu.vn.improveyoureng.data.remote.QuizJson;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class QuizDraftStore {
    private final File root;
    private final LongSupplier currentUser;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public QuizDraftStore(File noBackupDir, String apiBaseUrl, LongSupplier currentUser) {
        String server = UUID.nameUUIDFromBytes(apiBaseUrl.getBytes(StandardCharsets.UTF_8)).toString();
        root = new File(noBackupDir, "quiz-drafts/" + server);
        this.currentUser = currentUser;
    }

    public boolean isOwner(long userId) {
        return userId > 0 && userId == currentUser.getAsLong();
    }

    public Request findUnfinished(long userId, long topicId, Callback<QuizDraft> callback) {
        return enqueue(userId, false, () -> {
            File folder = topicFolder(userId, topicId);
            if (!folder.exists()) return null;
            File[] files = folder.listFiles((dir, name) -> name.endsWith(".json"));
            if (files == null) throw new IOException("quiz drafts");
            QuizDraft unfinished = null;
            for (File file : files) {
                QuizDraft draft = read(file);
                Quiz.Summary summary = draft.quiz.summary;
                if (summary.topicId != topicId || !file.getName().equals(summary.id + ".json")) {
                    throw new JSONException("draft identity");
                }
                if (!draft.submitted && (unfinished == null || summary.id < unfinished.quiz.summary.id)) {
                    unfinished = draft;
                }
            }
            return unfinished;
        }, callback);
    }

    public Request load(long userId, long topicId, long quizId, Callback<QuizDraft> callback) {
        return enqueue(userId, false, () -> {
            File file = new File(topicFolder(userId, topicId), quizId + ".json");
            if (!file.exists()) return null;
            QuizDraft draft = read(file);
            if (draft.quiz.summary.topicId != topicId || draft.quiz.summary.id != quizId) {
                throw new JSONException("draft identity");
            }
            return draft;
        }, callback);
    }

    public Request loadAttemptLayout(long userId, long quizId, UUID attemptId, Callback<Quiz> callback) {
        return enqueue(userId, false, () -> {
            File ownerFolder = new File(root, Long.toString(userId));
            if (!ownerFolder.exists()) return null;
            File[] topics = ownerFolder.listFiles(File::isDirectory);
            if (topics == null) throw new IOException("quiz drafts");
            for (File topic : topics) {
                File file = new File(topic, quizId + ".json");
                if (!file.exists()) continue;
                QuizDraft draft = read(file);
                if (draft.quiz.summary.id == quizId && attemptId.equals(draft.attemptId)) return draft.quiz;
            }
            return null;
        }, callback);
    }

    public void save(long userId, QuizDraft draft, Callback<QuizDraft> callback) {
        save(userId, draft, null, callback);
    }

    public void restart(long userId, QuizDraft receipt, Callback<QuizDraft> callback) {
        if (!receipt.submitted) throw new IllegalArgumentException("Quiz chưa được nộp");
        save(userId, QuizDraft.start(receipt.quiz), receipt.attemptId, callback);
    }

    private void save(long userId, QuizDraft draft, UUID previousAttempt, Callback<QuizDraft> callback) {
        enqueue(userId, true, () -> {
            Quiz.Summary quiz = draft.quiz.summary;
            File folder = topicFolder(userId, quiz.topicId);
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("quiz drafts");
            File target = new File(folder, quiz.id + ".json");
            QuizDraft previous = target.exists() ? read(target) : null;
            if (previousAttempt != null) {
                if (previous == null) throw new IOException("quiz receipt missing");
                // Replace only the receipt the learner chose to restart.
                if (!previous.submitted || !previousAttempt.equals(previous.attemptId)) return previous;
            } else if (draft.submitted) {
                if (previous == null) throw new IOException("quiz submission missing");
                if (previous.submitted || !draft.attemptId.equals(previous.attemptId)) return previous;
            } else if (previous != null && previous.attemptId != null) {
                return previous;
            }
            byte[] content = QuizJson.encode(draft).getBytes(StandardCharsets.UTF_8);
            AtomicFile file = new AtomicFile(target);
            FileOutputStream output = file.startWrite();
            try {
                output.write(content);
                output.getFD().sync();
                file.finishWrite(output);
            } catch (IOException | RuntimeException ex) {
                file.failWrite(output);
                throw ex;
            }
            if (draft.attemptId != null && !Arrays.equals(content, file.readFully())) {
                throw new IOException("quiz submission was not committed");
            }
            return draft;
        }, callback);
    }

    private File topicFolder(long userId, long topicId) {
        return new File(root, userId + "/" + topicId);
    }

    private static QuizDraft read(File file) throws IOException, JSONException {
        return QuizJson.draft(new String(new AtomicFile(file).readFully(), StandardCharsets.UTF_8));
    }

    private interface Work<T> {
        T run() throws IOException, JSONException;
    }

    private <T> Request enqueue(long userId, boolean write, Work<T> work, Callback<T> callback) {
        AtomicBoolean cancelled = new AtomicBoolean();
        if (!isOwner(userId)) {
            main.post(() -> {
                if (!cancelled.get()) callback.onError(new ApiError("AUTH_REQUIRED", "Vui lòng đăng nhập lại."));
            });
            return () -> cancelled.set(true);
        }
        worker.execute(() -> {
            // Finish queued writes under their original account; never deliver them to a different account.
            if (!write && (cancelled.get() || !isOwner(userId))) return;
            try {
                T result = work.run();
                main.post(() -> {
                    if (!cancelled.get() && isOwner(userId)) callback.onSuccess(result);
                });
            } catch (IOException | JSONException | RuntimeException ex) {
                main.post(() -> {
                    if (!cancelled.get() && isOwner(userId)) {
                        callback.onError(new ApiError("QUIZ_DRAFT_ERROR", write
                                ? "Chưa lưu được bản nháp. Vui lòng thử lại."
                                : "Không đọc được bản nháp Quiz."));
                    }
                });
            }
        });
        return () -> cancelled.set(true);
    }
}
