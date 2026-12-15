package stu.edu.vn.improveyoureng;

import android.content.ContextWrapper;
import androidx.test.espresso.idling.CountingIdlingResource;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import stu.edu.vn.improveyoureng.data.model.*;
import stu.edu.vn.improveyoureng.data.remote.EncryptedSessionStore;
import stu.edu.vn.improveyoureng.data.repository.*;

public final class TestTopicApplication extends TopicApplication {
    @Override protected EncryptedSessionStore createSessionStore() {
        EncryptedSessionStore store = testSessionStore();
        var arguments = InstrumentationRegistry.getArguments();
        if (!"verify".equals(arguments.getString("learningRestart"))
                && !"reopen".equals(arguments.getString("offlineLearning"))
                && !"restore".equals(arguments.getString("quizPhase"))
                && !"verifyExpired".equals(arguments.getString("authOfflinePhase"))
                && !"send".equals(arguments.getString("quizSubmit"))
                && !"receipt".equals(arguments.getString("quizSubmit"))
                && !"resume".equals(arguments.getString("storySubmit"))
                && !"replacement".equals(arguments.getString("storyPublication"))
                && !"hidden".equals(arguments.getString("storyPublication"))) store.clear();
        return store;
    }
    EncryptedSessionStore testSessionStore() {
        return new EncryptedSessionStore(new ContextWrapper(this) {
            @Override public File getNoBackupFilesDir() {
                File directory = new File(super.getNoBackupFilesDir(), "instrumentation");
                if (!directory.isDirectory() && !directory.mkdirs()) {
                    throw new IllegalStateException("Cannot create instrumentation session directory");
                }
                return directory;
            }
        });
    }

    long dailyTestOwner;
    stu.edu.vn.improveyoureng.ui.daily.DailyRepository dailyTestRepository;
    @Override public long currentUserId() {
        return dailyTestOwner > 0 ? dailyTestOwner : super.currentUserId();
    }
    @Override public stu.edu.vn.improveyoureng.ui.daily.DailyRepository getDailyRepository() {
        return dailyTestRepository == null ? super.getDailyRepository() : dailyTestRepository;
    }

    QuizRepository quizTestRepository;
    stu.edu.vn.improveyoureng.data.local.QuizDraftStore quizTestDraftStore;
    @Override public QuizRepository getQuizRepository() {
        return quizTestRepository == null ? super.getQuizRepository() : quizTestRepository;
    }
    @Override public stu.edu.vn.improveyoureng.data.local.QuizDraftStore getQuizDraftStore() {
        return quizTestDraftStore == null ? super.getQuizDraftStore() : quizTestDraftStore;
    }

    boolean authRequired;
    stu.edu.vn.improveyoureng.data.repository.AuthRepository authRepository;
    @Override public boolean enforceAuthentication() { return authRequired; }
    @Override public stu.edu.vn.improveyoureng.data.repository.AuthRepository getAuthRepository() {
        return authRepository==null?super.getAuthRepository():authRepository;
    }
    stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper.EngineFactory ttsEngineFactory;
    @Override public stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper createTtsHelper(
            java.util.function.Consumer<stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper.Status> listener) {
        if (ttsEngineFactory == null) return super.createTtsHelper(listener);
        return new stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper(ttsEngineFactory,
                new android.os.Handler(android.os.Looper.getMainLooper())::post, listener);
    }
    private final AiRepository emptyAiNotebook = new AiRepository() {
        @Override public TopicRepository.Request savedWords(AuthRepository.Callback<List<AiWord>> callback) {
            callback.onSuccess(List.of());
            return () -> {};
        }

        @Override public TopicRepository.Request lookup(String word, AuthRepository.Callback<AIWordResult> callback) {
            throw new AssertionError("AI lookup requires the authenticated fixture");
        }

        @Override public TopicRepository.Request feedback(String sentence,
                                                          AuthRepository.Callback<SentenceFeedback> callback) {
            throw new AssertionError("AI feedback requires the authenticated fixture");
        }

        @Override public TopicRepository.Request save(AIWordResult result, AuthRepository.Callback<Void> callback) {
            throw new AssertionError("AI save requires the authenticated fixture");
        }

        @Override public TopicRepository.Request remove(AiWord word, AuthRepository.Callback<Void> callback) {
            throw new AssertionError("AI remove requires the authenticated fixture");
        }
    };
    @Override public AiRepository getAiRepository() {
        return authRequired ? super.getAiRepository() : emptyAiNotebook;
    }

    NotebookRepository notebookRepository;
    private final NotebookRepository demoNotebook = new MockNotebookRepository();
    @Override public NotebookRepository getNotebookRepository() {
        if (notebookRepository != null) return notebookRepository;
        return authRequired ? super.getNotebookRepository() : demoNotebook;
    }
    TrackingRepository repository;
    @Override public TopicRepository getTopicRepository() { return repository == null ? super.getTopicRepository() : repository; }

    static final class TrackingAuth implements AuthRepository {
        final AuthRepository delegate;
        final CountingIdlingResource idle=new CountingIdlingResource("Real Auth UI");
        TrackingAuth(AuthRepository delegate) { this.delegate=delegate; }
        interface Start<T> { TopicRepository.Request start(AuthRepository.Callback<T> callback); }
        <T> TopicRepository.Request track(AuthRepository.Callback<T> callback,Start<T> start) {
            idle.increment();AtomicBoolean done=new AtomicBoolean();Runnable finish=() -> { if(done.compareAndSet(false,true))idle.decrement(); };
            TopicRepository.Request request=start.start(new AuthRepository.Callback<T>() {
                public void onSuccess(T result) { try { callback.onSuccess(result); }finally { finish.run(); } }
                public void onError(ApiError error) { try { callback.onError(error); }finally { finish.run(); } }
            });
            return () -> { request.cancel();finish.run(); };
        }
        public boolean hasSession() { return delegate.hasSession(); }
        public TopicRepository.Request register(String n,String e,String p,Callback<Void> cb) { return track(cb,c -> delegate.register(n,e,p,c)); }
        public TopicRepository.Request login(String e,String p,Callback<UserProfile> cb) { return track(cb,c -> delegate.login(e,p,c)); }
        public TopicRepository.Request restore(Callback<UserProfile> cb) { return track(cb,delegate::restore); }
        public TopicRepository.Request updateProfile(long owner, String name, byte[] photo, Callback<UserProfile> cb) {
            return track(cb, callback -> delegate.updateProfile(owner, name, photo, callback));
        }
        public TopicRepository.Request loadAvatar(long owner, Callback<byte[]> cb) {
            return track(cb, callback -> delegate.loadAvatar(owner, callback));
        }
        public TopicRepository.Request changePassword(String current, String replacement, Callback<Void> cb) {
            return track(cb, callback -> delegate.changePassword(current, replacement, callback));
        }
        public TopicRepository.Request logout(Callback<String> cb) { return track(cb,delegate::logout); }
    }
    static final class TrackingRepository extends RequestTracker implements TopicRepository {
        final TopicRepository delegate;
        int topicCalls, vocabularyCalls;
        TrackingRepository(TopicRepository delegate) { super("Topic requests"); this.delegate = delegate; }
        @Override public Request getTopics(Callback<Topic> callback) {
            topicCalls++;
            return track(callback, wrapped -> delegate.getTopics(wrapped));
        }
        @Override public Request getVocabulary(long id, Callback<Vocabulary> callback) {
            vocabularyCalls++;
            return track(callback, wrapped -> delegate.getVocabulary(id, wrapped));
        }
    }
    static final class TrackingNotebook extends RequestTracker implements NotebookRepository {
        final NotebookRepository delegate;
        int reads, writes;
        TrackingNotebook(NotebookRepository delegate) { super("Notebook requests"); this.delegate = delegate; }
        @Override public TopicRepository.Request getSavedWords(TopicRepository.Callback<Vocabulary> callback) {
            reads++; return track(callback, wrapped -> delegate.getSavedWords(wrapped));
        }
        @Override public TopicRepository.Request save(Vocabulary word, TopicRepository.Callback<Vocabulary> callback) {
            writes++; return track(callback, wrapped -> delegate.save(word, wrapped));
        }
        @Override public TopicRepository.Request remove(long id, TopicRepository.Callback<Vocabulary> callback) {
            writes++; return track(callback, wrapped -> delegate.remove(id, wrapped));
        }
    }
    static class RequestTracker {
        final CountingIdlingResource idle;
        RequestTracker(String name) { idle = new CountingIdlingResource(name); }
        interface Start<T> { TopicRepository.Request start(TopicRepository.Callback<T> callback); }
        <T> TopicRepository.Request track(TopicRepository.Callback<T> callback, Start<T> start) {
            idle.increment();
            AtomicBoolean completed = new AtomicBoolean();
            Runnable finish = () -> { if (completed.compareAndSet(false, true)) idle.decrement(); };
            TopicRepository.Request request = start.start(new TopicRepository.Callback<T>() {
                @Override public void onSuccess(List<T> items) {
                    try { callback.onSuccess(items); } finally { finish.run(); }
                }
                @Override public void onError(ApiError error) {
                    try { callback.onError(error); } finally { finish.run(); }
                }
            });
            return () -> { request.cancel(); finish.run(); };
        }
    }
}
