package stu.edu.vn.improveyoureng.data.model;

import androidx.annotation.Nullable;

public final class Topic {
    public final long id;
    public final String name;
    @Nullable public final String description;
    public final int wordCount;

    public Topic(long id, String name, @Nullable String description, int wordCount) {
        if (id <= 0 || name == null || name.trim().isEmpty() || wordCount <= 0) {
            throw new IllegalArgumentException("Chủ đề phải có ID, tên và ít nhất một từ hợp lệ");
        }
        this.id = id;
        this.name = name;
        this.description = description;
        this.wordCount = wordCount;
    }
}
