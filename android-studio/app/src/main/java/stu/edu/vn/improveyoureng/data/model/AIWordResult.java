package stu.edu.vn.improveyoureng.data.model;

import androidx.annotation.Nullable;

public final class AIWordResult {
    public final AiWord entry;
    public final String contextVi;
    public final String nuanceVi;
    @Nullable public final Long vocabularyId;

    public AIWordResult(AiWord entry, String contextVi, String nuanceVi, @Nullable Long vocabularyId) {
        this.entry = entry;
        this.contextVi = contextVi;
        this.nuanceVi = nuanceVi;
        this.vocabularyId = vocabularyId;
    }
}
