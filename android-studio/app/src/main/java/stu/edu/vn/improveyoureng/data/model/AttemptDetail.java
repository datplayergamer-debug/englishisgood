package stu.edu.vn.improveyoureng.data.model;

public final class AttemptDetail {
    public final AttemptSummary summary;
    public final QuizResult quiz;
    public final Story.Result story;

    public AttemptDetail(AttemptSummary summary, QuizResult quiz) {
        this.summary = summary;
        this.quiz = quiz;
        this.story = null;
    }

    public AttemptDetail(AttemptSummary summary, Story.Result story) {
        this.summary = summary;
        this.quiz = null;
        this.story = story;
    }
}
