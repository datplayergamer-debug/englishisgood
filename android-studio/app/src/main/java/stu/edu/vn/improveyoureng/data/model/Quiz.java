package stu.edu.vn.improveyoureng.data.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Quiz {
    public static final String KEYS = "ABCD";

    public static final class Summary {
        public final long id;
        public final long topicId;
        public final String title;
        public final int questionCount;

        public Summary(long id, long topicId, String title, int questionCount) {
            this.id = id;
            this.topicId = topicId;
            this.title = title;
            this.questionCount = questionCount;
        }
    }

    public static final class Question {
        public final long id;
        public final String prompt;
        // Options are stored in A, B, C, D order.
        public final List<String> options;
        // Original option keys in display order for this attempt.
        public final String optionOrder;

        public Question(long id, String prompt, List<String> options) {
            this(id, prompt, options, KEYS);
        }

        public Question(long id, String prompt, List<String> options, String optionOrder) {
            this.id = id;
            this.prompt = prompt;
            this.options = Collections.unmodifiableList(new ArrayList<>(options));
            this.optionOrder = optionOrder;
        }

        public String optionTextAt(int position) {
            return options.get(KEYS.indexOf(optionOrder.charAt(position)));
        }
    }

    public final Summary summary;
    public final List<Question> questions;

    public Quiz(Summary summary, List<Question> questions) {
        this.summary = summary;
        this.questions = Collections.unmodifiableList(new ArrayList<>(questions));
    }

    public static boolean isOption(String key) {
        return key != null && key.length() == 1 && KEYS.indexOf(key.charAt(0)) >= 0;
    }
}
