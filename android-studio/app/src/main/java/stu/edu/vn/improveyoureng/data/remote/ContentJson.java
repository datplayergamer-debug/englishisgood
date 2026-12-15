package stu.edu.vn.improveyoureng.data.remote;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;

final class ContentJson {
    interface Item<T> { T parse(JSONObject object) throws JSONException; }

    static <T> List<T> list(ApiClient.Response response, Item<T> item) throws ApiClient.Failure {
        if (response.status != 200) throw ApiClient.invalidResponse();
        try {
            JSONArray array = new JSONArray(response.text);
            List<T> result = new ArrayList<>(array.length());
            for (int index = 0; index < array.length(); index++) {
                result.add(item.parse(array.getJSONObject(index)));
            }
            return result;
        } catch (JSONException | IllegalArgumentException ex) {
            throw ApiClient.invalidResponse();
        }
    }

    static Topic topic(JSONObject value) throws JSONException {
        long count = integer(value, "wordCount");
        if (count > Integer.MAX_VALUE || count <= 0) throw new JSONException("wordCount");
        return new Topic(integer(value, "id"), string(value, "name"),
                optionalString(value, "description"), (int) count);
    }

    static Vocabulary vocabulary(JSONObject value) throws JSONException {
        return new Vocabulary(integer(value, "id"), integer(value, "topicId"), string(value, "word"),
                string(value, "phonetic"), string(value, "meaningVi"), string(value, "exampleEn"),
                optionalString(value, "exampleVi"));
    }

    static long integer(JSONObject object, String key) throws JSONException {
        Object value = object.get(key);
        if (value instanceof Integer || value instanceof Long) return ((Number) value).longValue();
        throw new JSONException(key);
    }

    static String string(JSONObject object, String key) throws JSONException {
        Object value = object.get(key);
        if (value instanceof String) return (String) value;
        throw new JSONException(key);
    }

    private static String optionalString(JSONObject object, String key) throws JSONException {
        return object.isNull(key) ? null : string(object, key);
    }
}
