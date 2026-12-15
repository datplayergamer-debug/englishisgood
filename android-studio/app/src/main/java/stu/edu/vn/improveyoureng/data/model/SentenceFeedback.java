package stu.edu.vn.improveyoureng.data.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SentenceFeedback {
    public final String originalSentence;
    public final String commentVi;
    public final List<Issue> issues;
    public final String suggestedSentence;
    public final String translationVi;

    public SentenceFeedback(String originalSentence, String commentVi, List<Issue> issues, String suggestedSentence,
                            String translationVi) {
        this.originalSentence = originalSentence;
        this.commentVi = commentVi;
        this.issues = Collections.unmodifiableList(new ArrayList<>(issues));
        this.suggestedSentence = suggestedSentence;
        this.translationVi = translationVi;
    }

    public static final class Issue {
        public final String fragment;
        public final String explanationVi;

        public Issue(String fragment, String explanationVi) {
            this.fragment = fragment;
            this.explanationVi = explanationVi;
        }
    }
}
