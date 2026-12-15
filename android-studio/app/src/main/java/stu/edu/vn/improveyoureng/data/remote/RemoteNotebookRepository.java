package stu.edu.vn.improveyoureng.data.remote;

import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.NotebookRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class RemoteNotebookRepository implements NotebookRepository {
    private static final String NOTEBOOK = "/me/notebook";
    private final RemoteAuthRepository auth;

    public RemoteNotebookRepository(RemoteAuthRepository auth) { this.auth = auth; }

    @Override public Request getSavedWords(Callback<Vocabulary> callback) {
        return auth.content(RemoteNotebookRepository::read, callback);
    }

    @Override public Request save(Vocabulary word, Callback<Vocabulary> callback) {
        return update("PUT", word.id, callback);
    }

    @Override public Request remove(long wordId, Callback<Vocabulary> callback) {
        return update("DELETE", wordId, callback);
    }

    private Request update(String method, long wordId, Callback<Vocabulary> callback) {
        return auth.content(call -> {
            try {
                ApiClient.Response response = call.send(method, NOTEBOOK + "/" + wordId);
                if (response.status != 204) throw ApiClient.invalidResponse();
            } catch (ApiClient.Failure ex) {
                if (ex.status != 0) throw ex;
                throw reloadRequired(ex, "Chưa xác nhận được thay đổi. Vui lòng tải lại sổ tay.");
            }
            try {
                return read(call);
            } catch (ApiClient.Failure ex) {
                if (ex.status == 401) throw ex;
                throw reloadRequired(ex, "Máy chủ đã lưu thay đổi. Vui lòng tải lại sổ tay để cập nhật danh sách.");
            }
        }, callback);
    }

    private static ApiClient.Failure reloadRequired(ApiClient.Failure failure, String message) {
        return new ApiClient.Failure(failure.status, new ApiError(RELOAD_REQUIRED, message));
    }

    private static List<Vocabulary> read(RemoteAuthRepository.ContentCall call) throws Exception {
        return ContentJson.list(call.send("GET", NOTEBOOK), ContentJson::vocabulary);
    }
}
