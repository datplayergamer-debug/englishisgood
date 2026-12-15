package stu.edu.vn.improveyoureng.data.model;

import androidx.annotation.Nullable;

public final class Vocabulary {
    public final long id;
    public final long topicId;
    public final String word;
    public final String phonetic;
    public final String meaningVi;
    public final String exampleEn;
    @Nullable public final String exampleVi;

    public Vocabulary(long id, long topicId, String word, String phonetic, String meaningVi,
                      String exampleEn, @Nullable String exampleVi) {
        if (id <= 0 || topicId <= 0 || blank(word) || blank(phonetic)
                || blank(meaningVi) || blank(exampleEn)) {
            throw new IllegalArgumentException("Từ vựng xuất bản thiếu ID hoặc nội dung học tập");
        }
        this.id = id;
        this.topicId = topicId;
        this.word = word;
        this.phonetic = phonetic;
        this.meaningVi = meaningVi;
        this.exampleEn = exampleEn;
        this.exampleVi = exampleVi;
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
