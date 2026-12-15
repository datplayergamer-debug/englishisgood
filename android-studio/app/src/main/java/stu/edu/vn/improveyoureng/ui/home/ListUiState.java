package stu.edu.vn.improveyoureng.ui.home;

import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;

public final class ListUiState<T> {
    public enum Status { LOADING, CONTENT, EMPTY, ERROR }
    public final Status status;
    public final List<T> items;
    @Nullable public final ApiError error;

    private ListUiState(Status status, List<T> items, @Nullable ApiError error) {
        this.status = status;
        this.items = items;
        this.error = error;
    }

    public static <T> ListUiState<T> loading() {
        return new ListUiState<>(Status.LOADING, Collections.emptyList(), null);
    }

    public static <T> ListUiState<T> success(List<T> items) {
        return new ListUiState<>(items.isEmpty() ? Status.EMPTY : Status.CONTENT,
                Collections.unmodifiableList(new ArrayList<>(items)), null);
    }

    public static <T> ListUiState<T> error(ApiError error) {
        return new ListUiState<>(Status.ERROR, Collections.emptyList(), error);
    }
}
