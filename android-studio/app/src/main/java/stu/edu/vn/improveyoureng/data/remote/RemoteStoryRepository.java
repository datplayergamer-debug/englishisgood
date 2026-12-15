package stu.edu.vn.improveyoureng.data.remote;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.StoryRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;
import static stu.edu.vn.improveyoureng.data.remote.ContentJson.integer;
import static stu.edu.vn.improveyoureng.data.remote.ContentJson.string;

public final class RemoteStoryRepository implements StoryRepository {
    private static final Pattern MARKER = Pattern.compile("\\{\\{([1-9][0-9]*)\\}\\}");
    private final RemoteAuthRepository auth;

    public RemoteStoryRepository(RemoteAuthRepository auth) {
        this.auth = auth;
    }

    @Override public Request submit(long owner, JSONObject payload, Callback<Story.Result> callback) {
        return auth.postContent(owner, "/story-attempts", payload, response -> parse(response, row -> {
            require(string(row, "attemptId").equals(string(payload, "attemptId"))
                    && integer(row, "storyId") == integer(payload, "storyId")
                    && string(row, "mode").equals(string(payload, "mode")));
            var answers = payload.getJSONArray("answers");
            return result(row, row.getJSONArray("review"), answers);
        }), callback);
    }

    @Override public Request history(Callback<List<Story.HistoryItem>> callback) {
        return auth.contentValue(call -> ContentJson.list(call.send("GET", "/me/attempts?type=STORY"),
                RemoteStoryRepository::historyItem), callback);
    }

    @Override public Request attempt(Story.HistoryItem item, Callback<Story.Result> callback) {
        return auth.contentValue(call -> parse(call.send("GET", "/me/attempts/" + item.attemptId + "?type=STORY"), row -> {
            JSONObject summary = row.getJSONObject("summary");
            var saved = historyItem(summary);
            require(saved.attemptId.equals(item.attemptId) && saved.topicId == item.topicId
                    && saved.storyId == item.storyId && saved.mode == item.mode);
            return result(summary, row.getJSONArray("review"), null);
        }), callback);
    }

    static Story.HistoryItem historyItem(JSONObject row) throws JSONException {
        long topic = integer(row, "topicId");
        long story = integer(row, "storyId");
        require(topic > 0 && story > 0 && "STORY".equals(string(row, "type")));
        try {
            String rawId = string(row, "attemptId");
            var id = java.util.UUID.fromString(rawId);
            require(rawId.equals(id.toString()));
            return new Story.HistoryItem(id, topic, story, string(row, "storyTitle"),
                    Story.Mode.valueOf(string(row, "mode")), score(row),
                    java.time.Instant.parse(string(row, "submittedAt")));
        } catch (IllegalArgumentException | java.time.DateTimeException ex) {
            throw new JSONException("Invalid story history");
        }
    }

    static Story.Result result(JSONObject summary, org.json.JSONArray review, org.json.JSONArray answers)
            throws JSONException {
        require(review.length() > 0 && integer(summary, "totalCount") == review.length()
                && (answers == null || review.length() == answers.length()));
        var items = new ArrayList<Story.Review>();
        var ids = new HashSet<Long>();
        int correct = 0;
        for (int i = 0; i < review.length(); i++) {
            var item = review.getJSONObject(i);
            long vocabularyId = integer(item, "vocabularyId");
            long blankId = integer(item, "blankId");
            require(vocabularyId > 0 && blankId > 0 && ids.add(blankId)
                    && (answers == null || blankId == integer(answers.getJSONObject(i), "blankId"))
                    && item.get("isCorrect") instanceof Boolean && item.has("submittedText"));
            boolean matched = item.getBoolean("isCorrect");
            if (matched) correct++;
            items.add(new Story.Review(vocabularyId, item.isNull("submittedText") ? null : string(item, "submittedText"),
                    string(item, "correctText"), matched));
        }
        require(correct == integer(summary, "correctCount"));
        BigDecimal expected = BigDecimal.valueOf(correct * 10L)
                .divide(BigDecimal.valueOf(review.length()), 2, java.math.RoundingMode.HALF_UP);
        require(expected.compareTo(score(summary)) == 0);
        return new Story.Result(expected, items);
    }

    private static BigDecimal score(JSONObject row) throws JSONException {
        Object score = row.get("score");
        require(score instanceof Number);
        BigDecimal value = new BigDecimal(score.toString());
        require(value.signum() >= 0 && value.compareTo(BigDecimal.TEN) <= 0);
        return value;
    }

    @Override public Request list(long topicId, Callback<List<Story.Summary>> callback) {
        return auth.learning("/topics/" + topicId + "/stories", response -> {
            var ids = new HashSet<Long>();
            return ContentJson.list(response, row -> {
                var summary = summary(row, topicId);
                require(ids.add(summary.id));
                return summary;
            });
        }, callback);
    }

    @Override public Request readRandom(long topicId, Callback<Story.Reading> callback) {
        class Selection implements Callback<List<Story.Summary>>, Request {
            private Request listing;
            private Request reading;
            private boolean cancelled;

            @Override public void onSuccess(List<Story.Summary> stories) {
                if (cancelled) return;
                if (stories.isEmpty()) {
                    callback.onError(new ApiError("STORY_EMPTY", "Chủ đề này chưa có truyện."));
                    return;
                }
                int index = ThreadLocalRandom.current().nextInt(stories.size());
                reading = read(topicId, stories.get(index).id, callback);
            }

            @Override public void onError(ApiError error) {
                if (!cancelled) callback.onError(error);
            }

            @Override public void cancel() {
                cancelled = true;
                listing.cancel();
                if (reading != null) reading.cancel();
            }
        }
        var selection = new Selection();
        selection.listing = list(topicId, selection);
        return selection;
    }

    @Override public Request read(long topicId, long id, Callback<Story.Reading> callback) {
        return auth.learning("/stories/" + id, response -> parse(response, row -> {
            var summary = summary(row, topicId);
            require(summary.id == id);
            String content = string(row, "content");
            var raw = row.getJSONArray("keywords");
            require(raw.length() == summary.keywordCount);
            var keywords = new ArrayList<Story.Keyword>();
            int previousEnd = 0;
            for (int index = 0; index < raw.length(); index++) {
                var keyword = raw.getJSONObject(index);
                long start = integer(keyword, "start");
                long end = integer(keyword, "end");
                long vocabularyId = integer(keyword, "vocabularyId");
                require(start >= previousEnd && end > start && end <= content.length() && vocabularyId > 0);
                keywords.add(new Story.Keyword(vocabularyId, (int) start, (int) end));
                previousEnd = (int) end;
            }
            String translationVi = row.isNull("translationVi") ? "" : row.getString("translationVi");
            return new Story.Reading(summary, content, translationVi, keywords);
        }), callback);
    }

    @Override public Request exercise(long id, Story.Mode mode, Callback<Story.Exercise> callback) {
        return auth.contentValue(call -> parse(call.send("GET", "/stories/" + id + "/test?mode=" + mode), row -> {
            require(integer(row, "storyId") == id && mode.name().equals(string(row, "mode")));
            String template = string(row, "contentWithBlanks");
            var markers = MARKER.matcher(template);
            var raw = row.getJSONArray("blanks");
            require(raw.length() >= 5);
            var blanks = new ArrayList<Story.Blank>();
            var ids = new HashSet<Long>();
            int previous = 0;
            for (int index = 0; index < raw.length(); index++) {
                var blank = raw.getJSONObject(index);
                long position = integer(blank, "position");
                long blankId = integer(blank, "blankId");
                require(position > previous && position <= Integer.MAX_VALUE && blankId > 0 && ids.add(blankId)
                        && markers.find() && Long.toString(position).equals(markers.group(1)));
                blanks.add(new Story.Blank(blankId, (int) position));
                previous = (int) position;
            }
            require(!markers.find());
            var bank = new ArrayList<String>();
            if (mode == Story.Mode.EASY) {
                var words = row.getJSONArray("wordBank");
                require(words.length() == blanks.size());
                for (int index = 0; index < words.length(); index++) {
                    Object word = words.get(index);
                    require(word instanceof String && !((String) word).trim().isEmpty());
                    bank.add((String) word);
                }
            }
            return new Story.Exercise(template, blanks, bank);
        }), callback);
    }

    private static Story.Summary summary(JSONObject row, long topicId) throws JSONException {
        long id = integer(row, "id");
        long count = integer(row, "keywordCount");
        require(id > 0 && integer(row, "topicId") == topicId && count >= 5 && count <= Integer.MAX_VALUE);
        return new Story.Summary(id, string(row, "title"), (int) count);
    }

    static <T> T parse(ApiClient.Response response, ContentJson.Item<T> parser) throws ApiClient.Failure {
        if (response.status != 200) throw ApiClient.invalidResponse();
        try {
            return parser.parse(new JSONObject(response.text));
        } catch (JSONException ex) {
            throw ApiClient.invalidResponse();
        }
    }

    private static void require(boolean valid) throws JSONException {
        if (!valid) throw new JSONException("Invalid story response");
    }
}
