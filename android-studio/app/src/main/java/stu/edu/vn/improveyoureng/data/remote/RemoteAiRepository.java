package stu.edu.vn.improveyoureng.data.remote;

import android.net.Uri;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.AIWordResult;
import stu.edu.vn.improveyoureng.data.model.AiWord;
import stu.edu.vn.improveyoureng.data.model.SentenceFeedback;
import stu.edu.vn.improveyoureng.data.repository.AiRepository;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class RemoteAiRepository implements AiRepository {
    private static final String SAVED = "/me/notebook/ai-words";
    private final RemoteAuthRepository auth;

    public RemoteAiRepository(RemoteAuthRepository auth) { this.auth = auth; }

    @Override public Request lookup(String word, Callback<AIWordResult> callback) {
        return send("POST", "/ai/word-lookup", json("word", word), response -> {
            JSONObject result = object(response);
            Long id = result.get("vocabularyId") == JSONObject.NULL ? null : ContentJson.integer(result, "vocabularyId");
            if (id != null && id <= 0) throw ApiClient.invalidResponse();
            return new AIWordResult(word(result), text(result, "contextVi"), text(result, "nuanceVi"), id);
        }, callback);
    }

    @Override public Request feedback(String sentence, Callback<SentenceFeedback> callback) {
        return send("POST", "/ai/sentence-feedback", json("sentence", sentence), response -> {
            JSONObject result = object(response);
            var items = result.getJSONArray("issues");
            List<SentenceFeedback.Issue> issues = new ArrayList<>();
            for (int i = 0; i < items.length(); i++) {
                JSONObject issue = items.getJSONObject(i);
                if (!"SPELLING".equals(text(issue, "type"))) throw ApiClient.invalidResponse();
                issues.add(new SentenceFeedback.Issue(text(issue, "fragment"), text(issue, "explanationVi")));
            }
            return new SentenceFeedback(text(result, "originalSentence"), text(result, "commentVi"),
                    issues, text(result, "suggestedSentence"), text(result, "translationVi"));
        }, callback);
    }

    @Override public Request savedWords(Callback<List<AiWord>> callback) {
        return send("GET", SAVED, null, response -> ContentJson.list(response, RemoteAiRepository::word), callback);
    }

    @Override public Request save(AIWordResult result, Callback<Void> callback) {
        AiWord entry = result.entry;
        if (result.vocabularyId != null) {
            return send("PUT", "/me/notebook/" + result.vocabularyId, null, RemoteAiRepository::noContent, callback);
        }
        JSONObject body = json("meaningVi", entry.meaningVi, "exampleEn", entry.exampleEn, "exampleVi", entry.exampleVi);
        return send("PUT", SAVED + "/" + Uri.encode(entry.word), body, RemoteAiRepository::noContent, callback);
    }

    @Override public Request remove(AiWord word, Callback<Void> callback) {
        return send("DELETE", SAVED + "/" + Uri.encode(word.word), null, RemoteAiRepository::noContent, callback);
    }

    private <T> Request send(String method, String path, JSONObject body,
                             RemoteAuthRepository.ContentResponse<T> reader, Callback<T> callback) {
        return auth.accountContent(auth.currentUserId(), method, path, body, () -> true, response -> {
            try {
                return reader.read(response);
            } catch (JSONException ex) {
                throw ApiClient.invalidResponse();
            }
        }, callback);
    }

    private static Void noContent(ApiClient.Response response) throws ApiClient.Failure {
        if (response.status != 204) throw ApiClient.invalidResponse();
        return null;
    }

    private static JSONObject object(ApiClient.Response response) throws JSONException, ApiClient.Failure {
        if (response.status != 200) throw ApiClient.invalidResponse();
        return new JSONObject(response.text);
    }

    private static AiWord word(JSONObject value) throws JSONException {
        return new AiWord(text(value, "word"), text(value, "meaningVi"), text(value, "exampleEn"), text(value, "exampleVi"));
    }

    private static String text(JSONObject value, String key) throws JSONException {
        String text = ContentJson.string(value, key);
        if (AiWord.trim(text).isEmpty()) throw new JSONException(key);
        return text;
    }

    private static JSONObject json(String... pairs) {
        JSONObject object = new JSONObject();
        try {
            for (int i = 0; i < pairs.length; i += 2) object.put(pairs[i], pairs[i + 1]);
        } catch (JSONException ex) {
            throw new IllegalArgumentException(ex);
        }
        return object;
    }
}
