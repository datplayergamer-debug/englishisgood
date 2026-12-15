package stu.edu.vn.improveyoureng.ui.leaderboard;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.WeeklyLeaderboard;
import stu.edu.vn.improveyoureng.data.remote.RemoteLeaderboardRepository;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class LeaderboardViewModel extends ViewModel {
    static final class State {
        final WeeklyLeaderboard board;
        final ApiError error;

        State(WeeklyLeaderboard board, ApiError error) {
            this.board = board;
            this.error = error;
        }
    }

    final MutableLiveData<State> state = new MutableLiveData<>();
    private Request request;

    void load(RemoteLeaderboardRepository repository, long owner) {
        if (request != null) request.cancel();
        state.setValue(new State(null, null));
        request = repository.current(owner, new Callback<WeeklyLeaderboard>() {
            @Override public void onSuccess(WeeklyLeaderboard board) {
                request = null;
                state.setValue(new State(board, null));
            }

            @Override public void onError(ApiError error) {
                request = null;
                state.setValue(new State(null, error));
            }
        });
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
    }
}
