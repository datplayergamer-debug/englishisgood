package stu.edu.vn.improveyoureng.ui.flashcard;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.ui.daily.DailyRepository;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import stu.edu.vn.improveyoureng.ui.home.ListUiState;

public final class FlashcardViewModel extends ViewModel {
    public static final class State {
        public final ListUiState<Vocabulary> data;
        public final int index;
        public final boolean back;
        public final boolean completed;

        private State(ListUiState<Vocabulary> data, int index, boolean back, boolean completed) {
            this.data = data;
            this.index = index;
            this.back = back;
            this.completed = completed;
        }
    }

    private final TopicRepository repository;
    private final long topicId;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private TopicRepository.Request request;
    private TopicRepository.Request completionRequest;
    private DailyRepository daily;
    private long owner;
    private LongSupplier account;
    private final UUID session = UUID.randomUUID();
    private boolean opened, confirmationPending;
    final MutableLiveData<Boolean> confirmed = new MutableLiveData<>();
    final MutableLiveData<ApiError> confirmationError = new MutableLiveData<>();

    public FlashcardViewModel(TopicRepository repository, long topicId) {
        this(repository, topicId, null, () -> 0);
    }

    private FlashcardViewModel(TopicRepository repository, long topicId, DailyRepository daily, LongSupplier account) {
        this.daily = daily;
        this.account = account;
        this.owner = account.getAsLong();
        this.repository = repository;
        this.topicId = topicId;
        load();
    }

    public LiveData<State> getState() { return state; }

    public void load() {
        State current = state.getValue();
        if (current != null && current.data.status != ListUiState.Status.ERROR) return;
        state.setValue(new State(ListUiState.loading(), 0, false, false));
        request = repository.getVocabulary(topicId, new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> words) {
                if (daily == null || owner <= 0 || words.isEmpty()) {
                    showWords(words);
                    return;
                }
                request = daily.startFlashcards(owner, session, topicId, new Callback<List<Long>>() {
                    @Override public void onSuccess(List<Long> ids) {
                        var indexed = new java.util.HashMap<Long, Vocabulary>();
                        for (var word : words) indexed.put(word.id, word);
                        if (!indexed.keySet().containsAll(ids)) {
                            showWords(words);
                            return;
                        }
                        opened = true;
                        showWords(ids.stream().map(indexed::get).collect(Collectors.toList()));
                    }
                    @Override public void onError(ApiError error) { showWords(words); }
                });
            }
            @Override public void onError(ApiError error) {
                state.setValue(new State(ListUiState.error(error), 0, false, false));
            }
        });
    }

    private void showWords(List<Vocabulary> words) {
        List<Vocabulary> deck = new ArrayList<>(words);
        Collections.shuffle(deck);
        state.setValue(new State(ListUiState.success(deck), 0, false, false));
    }

    void confirmCompletion() {
        if (confirmationPending || confirmed.getValue() != null || account.getAsLong() != owner) return;
        if (!opened) {
            confirmed.setValue(false);
            return;
        }
        confirmationPending = true;
        confirmationError.setValue(null);
        var cards = state.getValue().data.items.stream().map(word -> word.id).collect(Collectors.toList());
        completionRequest = daily.finishFlashcards(owner, session, cards, new Callback<Void>() {
            @Override public void onSuccess(Void ignored) {
                confirmationPending = false;
                if (account.getAsLong() == owner) confirmed.setValue(true);
            }
            @Override public void onError(ApiError error) {
                confirmationPending = false;
                if (account.getAsLong() == owner) confirmationError.setValue(error);
            }
        });
    }

    void acceptUnconfirmed() { confirmed.setValue(false); }

    private boolean canStudy(State current) {
        return current != null && current.data.status == ListUiState.Status.CONTENT && !current.completed;
    }

    public void flip() {
        State current = state.getValue();
        if (canStudy(current)) state.setValue(new State(current.data, current.index, !current.back, false));
    }

    public void previous() {
        State current = state.getValue();
        if (canStudy(current) && current.index > 0) {
            state.setValue(new State(current.data, current.index - 1, false, false));
        }
    }

    public void next() {
        State current = state.getValue();
        if (!canStudy(current)) return;
        boolean last = current.index == current.data.items.size() - 1;
        state.setValue(new State(current.data, last ? current.index : current.index + 1, false, last));
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
        if (completionRequest != null) completionRequest.cancel();
    }

    public static ViewModelProvider.Factory factory(TopicRepository repository, long topicId) {
        return factory(repository, topicId, null, () -> 0);
    }

    static ViewModelProvider.Factory factory(TopicRepository repository, long topicId, DailyRepository daily,
                                             LongSupplier account) {
        return new ViewModelProvider.Factory() {
            @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                if (!modelClass.isAssignableFrom(FlashcardViewModel.class)) throw new IllegalArgumentException("ViewModel không hỗ trợ");
                return modelClass.cast(new FlashcardViewModel(repository, topicId, daily, account));
            }
        };
    }
}
