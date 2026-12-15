package stu.edu.vn.improveyoureng;

import android.app.Application;
import android.app.Activity;
import android.os.SystemClock;
import android.net.ConnectivityManager;
import stu.edu.vn.improveyoureng.data.remote.RemoteAttemptHistoryRepository;
import stu.edu.vn.improveyoureng.data.repository.AttemptHistoryRepository;
import java.util.function.Consumer;
import stu.edu.vn.improveyoureng.data.local.QuizDraftStore;
import stu.edu.vn.improveyoureng.data.remote.EncryptedSessionStore;
import stu.edu.vn.improveyoureng.data.remote.RemoteAuthRepository;
import stu.edu.vn.improveyoureng.data.remote.RemotePasswordResetRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteAiRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteLeaderboardRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteItemShopRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteBadgeRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteNotebookRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteQuizRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteStoryRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteTopicRepository;
import stu.edu.vn.improveyoureng.data.remote.SessionStore;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.AiRepository;
import stu.edu.vn.improveyoureng.data.repository.NotebookRepository;
import stu.edu.vn.improveyoureng.data.repository.QuizRepository;
import stu.edu.vn.improveyoureng.data.repository.StoryRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.ui.auth.SessionGuard;
import stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper;
import stu.edu.vn.improveyoureng.ui.daily.DailyRepository;
import stu.edu.vn.improveyoureng.data.remote.RemoteDailyRepository;
import stu.edu.vn.improveyoureng.ui.daily.StudyTimeTracker;
import stu.edu.vn.improveyoureng.ui.daily.StudyLifecycle;

public class TopicApplication extends Application {
    private RemoteAuthRepository authRepository;
    private RemotePasswordResetRepository passwordResetRepository;
    private AiRepository aiRepository;
    private RemoteLeaderboardRepository leaderboardRepository;
    private RemoteItemShopRepository itemShopRepository;
    private RemoteBadgeRepository badgeRepository;
    private TopicRepository topicRepository;
    private NotebookRepository notebookRepository;
    private QuizRepository quizRepository;
    private StoryRepository storyRepository;
    private AttemptHistoryRepository attemptHistoryRepository;
    private QuizDraftStore quizDraftStore;
    private DailyRepository dailyRepository;
    private StudyLifecycle studyLifecycle;

    @Override public void onCreate() {
        super.onCreate();
        SessionGuard guard = new SessionGuard(this);
        registerActivityLifecycleCallbacks(guard);
        ConnectivityManager connectivity = getSystemService(ConnectivityManager.class);
        authRepository = new RemoteAuthRepository(BuildConfig.API_BASE_URL, createSessionStore(),
                () -> {
                    if (studyLifecycle != null) studyLifecycle.clear();
                    guard.onSessionChanged();
                }, connectivity, getNoBackupFilesDir());
        passwordResetRepository = new RemotePasswordResetRepository(authRepository);
        aiRepository = new RemoteAiRepository(authRepository);
        leaderboardRepository = new RemoteLeaderboardRepository(authRepository);
        itemShopRepository = new RemoteItemShopRepository(authRepository);
        badgeRepository = new RemoteBadgeRepository(authRepository);
        dailyRepository = new RemoteDailyRepository(authRepository, connectivity);
        studyLifecycle = new StudyLifecycle(new StudyTimeTracker(SystemClock::elapsedRealtime, dailyRepository),
                this::currentUserId);
        registerActivityLifecycleCallbacks(studyLifecycle);
        var remoteStories = new RemoteStoryRepository(authRepository);
        storyRepository = remoteStories;
        topicRepository = new RemoteTopicRepository(authRepository, remoteStories);
        notebookRepository = new RemoteNotebookRepository(authRepository);
        quizDraftStore = new QuizDraftStore(getNoBackupFilesDir(), BuildConfig.API_BASE_URL, authRepository::currentUserId);
        quizRepository = new RemoteQuizRepository(authRepository, connectivity, quizDraftStore);
        attemptHistoryRepository = new RemoteAttemptHistoryRepository(authRepository, quizRepository);
    }

    protected SessionStore createSessionStore() { return new EncryptedSessionStore(this); }
    public boolean enforceAuthentication() { return true; }
    public RemoteBadgeRepository getBadgeRepository() { return badgeRepository; }
    public RemoteItemShopRepository getItemShopRepository() { return itemShopRepository; }
    public RemoteLeaderboardRepository getLeaderboardRepository() { return leaderboardRepository; }
    public AiRepository getAiRepository() { return aiRepository; }
    public RemotePasswordResetRepository getPasswordResetRepository() { return passwordResetRepository; }
    public AuthRepository getAuthRepository() { return authRepository; }
    public NotebookRepository getNotebookRepository() { return notebookRepository; }
    public TopicRepository getTopicRepository() { return topicRepository; }
    public StoryRepository getStoryRepository() { return storyRepository; }
    public QuizRepository getQuizRepository() { return quizRepository; }
    public AttemptHistoryRepository getAttemptHistoryRepository() { return attemptHistoryRepository; }
    public QuizDraftStore getQuizDraftStore() { return quizDraftStore; }
    public long currentUserId() { return authRepository.currentUserId(); }

    public DailyRepository getDailyRepository() { return dailyRepository; }
    public void studyInteraction(Activity activity) { studyLifecycle.interaction(activity); }

    public TtsHelper createTtsHelper(Consumer<TtsHelper.Status> listener) {
        return new TtsHelper(this, listener);
    }
}
