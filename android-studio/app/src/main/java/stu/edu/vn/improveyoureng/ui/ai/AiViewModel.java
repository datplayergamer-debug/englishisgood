package stu.edu.vn.improveyoureng.ui.ai;

import android.os.SystemClock;
import androidx.annotation.NonNull;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import stu.edu.vn.improveyoureng.data.model.AIWordResult;
import stu.edu.vn.improveyoureng.data.model.AiWord;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.SentenceFeedback;
import stu.edu.vn.improveyoureng.data.repository.AiRepository;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.NotebookEntries;
import stu.edu.vn.improveyoureng.data.repository.NotebookRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

final class AiViewModel extends ViewModel {
    enum Screen { LOOKUP, RESULT, PRACTICE, FEEDBACK, ERROR }

    final MutableLiveData<Screen> screen = new MutableLiveData<>(Screen.LOOKUP);
    final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    final MutableLiveData<SaveState> saveState = new MutableLiveData<>(new SaveState(false, false, null));
    String lookupDraft = "";
    String sentenceDraft = "";
    boolean focusSentence;
    AIWordResult result;
    SentenceFeedback feedback;
    ApiError error;
    private Screen failedForm = Screen.LOOKUP;
    private long retryDeadline;
    private Request request;
    private Request saveRequest;
    private Request savedLookup;
    private final AiRepository repository;
    private final NotebookRepository notebook;

    AiViewModel(AiRepository repository, NotebookRepository notebook) {
        this.repository = repository;
        this.notebook = notebook;
    }

    void show(Screen next) {
        if (!Boolean.TRUE.equals(loading.getValue())) screen.setValue(next);
    }

    boolean back() {
        Screen current = screen.getValue();
        if (current == Screen.ERROR) show(failedForm);
        else if (current == Screen.RESULT || current == Screen.PRACTICE) show(Screen.LOOKUP);
        else if (current == Screen.FEEDBACK) show(Screen.PRACTICE);
        else return false;
        return !Boolean.TRUE.equals(loading.getValue());
    }

    void lookup() {
        if (!AiInput.validWord(lookupDraft)) return;
        this.<AIWordResult>submit(Screen.LOOKUP, callback -> repository.lookup(AiWord.trim(lookupDraft), callback), value -> {
            result = value;
            saveState.setValue(new SaveState(false, false, null));
            show(Screen.RESULT);
        });
    }

    void practice() {
        if (!AiInput.validSentence(sentenceDraft)) return;
        this.<SentenceFeedback>submit(Screen.PRACTICE, callback -> repository.feedback(AiWord.trim(sentenceDraft), callback), value -> {
            feedback = value;
            show(Screen.FEEDBACK);
        });
    }

    void editSentence() {
        focusSentence = true;
        show(Screen.PRACTICE);
    }

    void startNewSentence() {
        sentenceDraft = "";
        show(Screen.PRACTICE);
    }

    void retry() {
        if (failedForm == Screen.PRACTICE) practice();
        else lookup();
    }

    int waitSeconds() { return AiInput.waitSeconds(retryDeadline, SystemClock.elapsedRealtime()); }

    private <T> void submit(Screen form, Function<Callback<T>, Request> fetch, Consumer<T> received) {
        if (Boolean.TRUE.equals(loading.getValue())) return;
        failedForm = form;
        if (waitSeconds() > 0) {
            show(Screen.ERROR);
            return;
        }
        loading.setValue(true);
        request = fetch.apply(new Callback<T>() {
            @Override public void onSuccess(T data) {
                loading.setValue(false);
                received.accept(data);
            }
            @Override public void onError(ApiError failure) {
                error = failure;
                retryDeadline = SystemClock.elapsedRealtime() + failure.retryAfterSeconds * 1000L;
                loading.setValue(false);
                show(Screen.ERROR);
            }
        });
    }

    void refreshSaved() {
        AIWordResult requested = result;
        if (requested == null || saveState.getValue().pending) return;
        cancelSavedLookup();
        savedLookup = NotebookEntries.load(notebook, repository, new Callback<List<NotebookEntries.Entry>>() {
            @Override public void onSuccess(List<NotebookEntries.Entry> entries) {
                if (result != requested || saveState.getValue().pending) return;
                boolean saved = false;
                for (var entry : entries) {
                    if (requested.vocabularyId != null
                            ? entry.official != null && entry.official.id == requested.vocabularyId
                            : AiWord.key(entry.word).equals(AiWord.key(requested.entry.word))) {
                        saved = true;
                        break;
                    }
                }
                saveState.setValue(new SaveState(false, saved, null));
            }

            @Override public void onError(ApiError error) {
                // Saving remains available and idempotent if the saved state cannot be loaded.
            }
        });
    }

    private void cancelSavedLookup() {
        if (savedLookup != null) savedLookup.cancel();
    }

    void save() {
        SaveState current = saveState.getValue();
        if (result == null || current == null || current.pending || current.saved) return;
        cancelSavedLookup();
        AIWordResult requested = result;
        saveState.setValue(new SaveState(true, false, null));
        saveRequest = repository.save(requested, new Callback<Void>() {
            @Override public void onSuccess(Void ignored) {
                if (result == requested) saveState.setValue(new SaveState(false, true, null));
            }
            @Override public void onError(ApiError failure) {
                if (result == requested) saveState.setValue(new SaveState(false, false, failure));
            }
        });
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
        if (saveRequest != null) saveRequest.cancel();
        cancelSavedLookup();
    }

    static ViewModelProvider.Factory factory(AiRepository repository, NotebookRepository notebook) {
        return new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> type) {
                return type.cast(new AiViewModel(repository, notebook));
            }
        };
    }

    static final class SaveState {
        final boolean pending;
        final boolean saved;
        final ApiError error;

        SaveState(boolean pending, boolean saved, ApiError error) {
            this.pending = pending;
            this.saved = saved;
            this.error = error;
        }
    }
}
