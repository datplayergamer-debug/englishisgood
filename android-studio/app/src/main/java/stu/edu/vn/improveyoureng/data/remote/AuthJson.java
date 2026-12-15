package stu.edu.vn.improveyoureng.data.remote;
import java.time.Instant;
import org.json.*;
import stu.edu.vn.improveyoureng.data.model.*;
final class AuthJson {
    static UserProfile profile(JSONObject value) throws JSONException {
        return new UserProfile(value.getLong("id"),value.getString("email"),value.getString("displayName"),
                value.isNull("avatarUrl")?null:value.getString("avatarUrl"),value.getString("role"));
    }
    static AuthSession session(JSONObject value) throws JSONException {
        if(!"Bearer".equals(value.getString("tokenType"))) throw new JSONException("Token type");
        return new AuthSession(value.getString("accessToken"),Instant.parse(value.getString("expiresAt")).toEpochMilli(),
                value.getString("refreshToken"),Instant.parse(value.getString("refreshExpiresAt")).toEpochMilli(),profile(value.getJSONObject("user")));
    }
    static JSONObject json(AuthSession session) throws JSONException {
        UserProfile user=session.user;
        return new JSONObject().put("accessToken",session.accessToken).put("tokenType","Bearer")
                .put("expiresAt",Instant.ofEpochMilli(session.expiresAt).toString()).put("refreshToken",session.refreshToken)
                .put("refreshExpiresAt",Instant.ofEpochMilli(session.refreshExpiresAt).toString())
                .put("user",new JSONObject().put("id",user.id).put("email",user.email).put("displayName",user.displayName)
                        .put("avatarUrl",user.avatarUrl==null?JSONObject.NULL:user.avatarUrl).put("role",user.role));
    }
}
