package stu.edu.vn.improveyoureng.data.repository;

import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import stu.edu.vn.improveyoureng.data.model.AiWord;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class NotebookEntries {
    private NotebookEntries() {}

    public static Request load(NotebookRepository notebook, AiRepository ai, Callback<List<Entry>> callback) {
        Request[] aiRequest = new Request[1];
        Request catalog = notebook.getSavedWords(new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> official) {
                aiRequest[0] = ai.savedWords(new Callback<List<AiWord>>() {
                    @Override public void onSuccess(List<AiWord> words) { callback.onSuccess(merge(official, words)); }
                    @Override public void onError(ApiError error) {
                        if ("FORBIDDEN".equals(error.code)) callback.onSuccess(merge(official, Collections.emptyList()));
                        else callback.onError(error);
                    }
                });
            }

            @Override public void onError(ApiError error) { callback.onError(error); }
        });
        return () -> {
            catalog.cancel();
            if (aiRequest[0] != null) aiRequest[0].cancel();
        };
    }

    static List<Entry> merge(List<Vocabulary> official, List<AiWord> ai) {
        List<Entry> entries = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (Vocabulary word : official) {
            entries.add(new Entry(word, null, word.word, word.meaningVi));
            keys.add(AiWord.key(word.word));
        }
        for (AiWord word : ai) {
            if (keys.add(AiWord.key(word.word))) entries.add(new Entry(null, word, word.word, word.meaningVi));
        }
        return entries;
    }

    public static final class Entry {
        @Nullable public final Vocabulary official;
        @Nullable public final AiWord ai;
        public final String word;
        public final String meaning;

        private Entry(Vocabulary official, AiWord ai, String word, String meaning) {
            this.official = official;
            this.ai = ai;
            this.word = word;
            this.meaning = meaning;
        }
    }
}
