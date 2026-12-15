package stu.edu.vn.improveyoureng.data.repository;

import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public interface NotebookRepository {
    // The saved state could not be confirmed. Reload before offering another toggle.
    String RELOAD_REQUIRED = "NOTEBOOK_RELOAD_REQUIRED";

    Request getSavedWords(Callback<Vocabulary> callback);
    Request save(Vocabulary word, Callback<Vocabulary> callback);
    Request remove(long wordId, Callback<Vocabulary> callback);
}
