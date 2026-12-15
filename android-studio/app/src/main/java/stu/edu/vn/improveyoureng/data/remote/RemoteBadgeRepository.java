package stu.edu.vn.improveyoureng.data.remote;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.LearningBadge;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class RemoteBadgeRepository {
    private final RemoteAuthRepository auth;

    public RemoteBadgeRepository(RemoteAuthRepository auth) {
        this.auth = auth;
    }

    public Request refresh(long owner, Callback<List<LearningBadge>> callback) {
        return auth.accountContent(owner, "POST", "/me/badges/snapshot", null, () -> true,
                RemoteBadgeRepository::parse, callback);
    }

    private static List<LearningBadge> parse(ApiClient.Response response) throws ApiClient.Failure {
        var rows = ContentJson.list(response, row -> {
            try {
                var code = LearningBadge.Code.valueOf(ContentJson.string(row, "code"));
                Object earned = row.get("earnedAt");
                return new LearningBadge(code, earned == JSONObject.NULL ? null : Instant.parse(row.getString("earnedAt")));
            } catch (IllegalArgumentException | java.time.DateTimeException ex) {
                throw new JSONException("Invalid badge");
            }
        });
        var byCode = new EnumMap<LearningBadge.Code, LearningBadge>(LearningBadge.Code.class);
        for (LearningBadge row : rows) {
            if (byCode.put(row.code, row) != null) throw ApiClient.invalidResponse();
        }
        return new java.util.ArrayList<>(byCode.values());
    }
}
