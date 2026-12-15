package stu.edu.vn.improveyoureng.ui.quiz;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import stu.edu.vn.improveyoureng.data.local.QuizDraftStore;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Quiz;
import stu.edu.vn.improveyoureng.data.model.QuizDraft;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.QuizRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;

public final class QuizViewModel extends ViewModel {
    static final class State {
        @Nullable final QuizDraft draft;
        @Nullable final ApiError error;
        final boolean saved;
        final boolean saving;
        final boolean empty;

        State(@Nullable QuizDraft draft, @Nullable ApiError error, boolean saved, boolean saving) {
            this(draft, error, saved, saving, false);
        }

        State(@Nullable QuizDraft draft, @Nullable ApiError error, boolean saved, boolean saving, boolean empty) {
            this.draft = draft;
            this.error = error;
            this.saved = saved;
            this.saving = saving;
            this.empty = empty;
        }
    }

    private final QuizRepository repository;
    private final QuizDraftStore store;
    private final long userId;
    private final long topicId;
    private long quizId;
    private final boolean allowDownload;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private TopicRepository.Request request;
    private boolean openPlay;
    private boolean openResult;
    private boolean cleared;

    QuizViewModel(QuizRepository repository, QuizDraftStore store, long userId,
                  long topicId, long quizId, boolean allowDownload) {
        this.repository = repository;
        this.store = store;
        this.userId = userId;
        this.topicId = topicId;
        this.quizId = quizId;
        this.allowDownload = allowDownload;
        if (!allowDownload) load();
    }

    LiveData<State> state() { return state; }

    long quizId() { return quizId; }

    void load() {
        if (request != null) request.cancel();
        openPlay = false;
        state.setValue(new State(null, null, false, false));
        if (quizId > 0) loadSelected();
        else selectForTopic();
    }

    private void selectForTopic() {
        request = store.findUnfinished(userId, topicId, new AuthRepository.Callback<QuizDraft>() {
            @Override public void onSuccess(QuizDraft draft) {
                if (draft == null) choosePublished();
                else {
                    quizId = draft.quiz.summary.id;
                    state.setValue(new State(draft, null, true, false));
                }
            }

            @Override public void onError(ApiError error) { loadError(error); }
        });
    }

    private void choosePublished() {
        request = repository.list(topicId, new TopicRepository.Callback<Quiz.Summary>() {
            @Override public void onSuccess(List<Quiz.Summary> quizzes) {
                if (!store.isOwner(userId)) return;
                if (quizzes.isEmpty()) {
                    state.setValue(new State(null, null, false, false, true));
                    return;
                }
                quizId = quizzes.get(ThreadLocalRandom.current().nextInt(quizzes.size())).id;
                loadSelected();
            }

            @Override public void onError(ApiError error) { loadError(error); }
        });
    }

    private void loadSelected() {
        request = store.load(userId, topicId, quizId, new AuthRepository.Callback<QuizDraft>() {
            @Override public void onSuccess(QuizDraft draft) {
                if (draft != null) state.setValue(new State(draft, null, true, false));
                else if (allowDownload) download();
                else onError(new ApiError("QUIZ_DRAFT_MISSING", "Không tìm thấy bản nháp. Hãy mở lại Quiz từ chủ đề."));
            }
            @Override public void onError(ApiError error) { loadError(error); }
        });
    }

    private void download() {
        request = repository.detail(topicId, quizId, new AuthRepository.Callback<Quiz>() {
            @Override public void onSuccess(Quiz quiz) {
                if (store.isOwner(userId)) state.setValue(new State(QuizDraft.start(quiz), null, false, false));
            }
            @Override public void onError(ApiError error) { loadError(error); }
        });
    }

    private void loadError(ApiError error) {
        if (store.isOwner(userId)) state.setValue(new State(null, error, false, false));
    }

    void start() {
        State current = state.getValue();
        if (!store.isOwner(userId) || current == null || current.draft == null || current.saving || openPlay) return;
        openPlay = true;
        if (current.draft.submitted) restart();
        else if (current.saved) state.setValue(current);
        else save(current.draft);
    }

    void restart() {
        State current = state.getValue();
        if (!store.isOwner(userId) || current == null || current.draft == null
                || !current.draft.submitted || current.saving) return;
        QuizDraft receipt = current.draft;
        state.setValue(new State(receipt, null, true, true));
        store.restart(userId, receipt, new AuthRepository.Callback<QuizDraft>() {
            @Override public void onSuccess(QuizDraft stored) {
                if (!current(receipt)) return;
                if (stored.submitted) openPlay = false;
                state.setValue(new State(stored, null, true, false));
            }

            @Override public void onError(ApiError error) {
                if (!current(receipt)) return;
                openPlay = false;
                state.setValue(new State(receipt, error, true, false));
            }
        });
    }

    boolean takePlay() {
        State current = state.getValue();
        if (!store.isOwner(userId) || !openPlay || current == null || !current.saved) return false;
        openPlay = false;
        return true;
    }

    boolean takeResult() {
        if (!openResult || !store.isOwner(userId)) return false;
        openResult = false;
        return true;
    }

    void select(String key) {
        State current = state.getValue();
        if (current != null && current.draft != null) change(current, current.draft.select(key));
    }

    void move(int step) {
        State current = state.getValue();
        if (current != null && current.draft != null) change(current, current.draft.move(step));
    }

    private void change(State current, QuizDraft next) {
        if (next != current.draft) save(next);
    }

    void retry() {
        State current = state.getValue();
        if (current != null && current.draft != null) save(current.draft);
        else load();
    }

    private void save(QuizDraft draft) {
        if (!store.isOwner(userId)) return;
        state.setValue(new State(draft, null, false, true));
        store.save(userId, draft, new AuthRepository.Callback<QuizDraft>() {
            @Override public void onSuccess(QuizDraft stored) {
                if (current(draft)) state.setValue(new State(stored, null, true, false));
            }
            @Override public void onError(ApiError error) {
                if (!current(draft)) return;
                openPlay = false;
                state.setValue(new State(draft, error, false, false));
            }
        });
    }

    void submit() {
        State current = state.getValue();
        if (!store.isOwner(userId) || current == null || current.draft == null
                || !current.saved || current.saving || current.draft.submitted) return;
        QuizDraft draft = current.draft;
        if (draft.attemptId != null) {
            send(draft);
            return;
        }
        QuizDraft pending = draft.forSubmission();
        state.setValue(new State(pending, null, false, true));
        store.save(userId, pending, new AuthRepository.Callback<QuizDraft>() {
            @Override public void onSuccess(QuizDraft stored) {
                if (!current(pending)) return;
                if (stored.submitted) state.setValue(new State(stored, null, true, false));
                else send(stored);
            }
            @Override public void onError(ApiError error) {
                if (current(pending)) state.setValue(new State(draft, error, true, false));
            }
        });
    }

    private void send(QuizDraft pending) {
        if (!store.isOwner(userId)) return;
        state.setValue(new State(pending, null, true, true));
        request = repository.submit(userId, pending, new AuthRepository.Callback<Void>() {
            @Override public void onSuccess(Void ignored) {
                if (!current(pending) || !store.isOwner(userId)) return;
                store.save(userId, pending.receipt(), new AuthRepository.Callback<QuizDraft>() {
                    @Override public void onSuccess(QuizDraft stored) {
                        if (!current(pending)) return;
                        openResult = stored.submitted && pending.attemptId.equals(stored.attemptId);
                        state.setValue(new State(stored, null, true, false));
                    }
                    @Override public void onError(ApiError error) {
                        if (current(pending)) state.setValue(new State(pending, error, true, false));
                    }
                });
            }
            @Override public void onError(ApiError error) {
                if (current(pending) && store.isOwner(userId)) {
                    state.setValue(new State(pending, error, true, false));
                }
            }
        });
    }

    private boolean current(QuizDraft draft) {
        State current = state.getValue();
        return !cleared && current != null && current.draft == draft;
    }

    @Override protected void onCleared() {
        cleared = true;
        if (request != null) request.cancel();
    }
}
