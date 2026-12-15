package stu.edu.vn.improveyoureng.data.remote;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.WeeklyLeaderboard;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class RemoteLeaderboardRepository {
    private final RemoteAuthRepository auth;

    public RemoteLeaderboardRepository(RemoteAuthRepository auth) {
        this.auth = auth;
    }

    public Request current(long owner, Callback<WeeklyLeaderboard> callback) {
        return auth.accountContent(owner, "GET", "/me/weekly-leaderboard", null, () -> true,
                RemoteLeaderboardRepository::parse, callback);
    }

    private static WeeklyLeaderboard parse(ApiClient.Response response) throws ApiClient.Failure {
        if (response.status != 200) throw ApiClient.invalidResponse();
        try {
            var body = new JSONObject(response.text);
            var start = LocalDate.parse(body.getString("weekStart"));
            var end = LocalDate.parse(body.getString("weekEndExclusive"));
            var rows = body.getJSONArray("entries");
            if (start.getDayOfWeek() != DayOfWeek.MONDAY || !end.equals(start.plusWeeks(1))
                    || rows.length() > 20) throw ApiClient.invalidResponse();

            var entries = new ArrayList<WeeklyLeaderboard.Entry>();
            for (int i = 0; i < rows.length(); i++) {
                var row = rows.getJSONObject(i);
                String name = ContentJson.string(row, "displayName");
                long points = ContentJson.integer(row, "points");
                long rank = ContentJson.integer(row, "rank");
                if (name.trim().isEmpty() || points <= 0 || rank <= 0) throw ApiClient.invalidResponse();
                entries.add(new WeeklyLeaderboard.Entry(name, points, rank));
            }
            var me = body.getJSONObject("me");
            long points = ContentJson.integer(me, "points");
            Long rank = me.get("rank") == JSONObject.NULL ? null : ContentJson.integer(me, "rank");
            if (points < 0 || (rank == null ? points != 0 : points == 0 || rank <= 0)) {
                throw ApiClient.invalidResponse();
            }
            return new WeeklyLeaderboard(start, end, entries, points, rank);
        } catch (JSONException | DateTimeParseException ex) {
            throw ApiClient.invalidResponse();
        }
    }
}
