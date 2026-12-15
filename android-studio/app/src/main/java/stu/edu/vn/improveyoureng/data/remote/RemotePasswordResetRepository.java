package stu.edu.vn.improveyoureng.data.remote;

import java.util.Map;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class RemotePasswordResetRepository {
    private static final String PATH = "/auth/password-reset";
    private final RemoteAuthRepository auth;

    public RemotePasswordResetRepository(RemoteAuthRepository auth) {
        this.auth = auth;
    }

    public Request sendCode(String email, Callback<Void> callback) {
        return auth.postGuest(PATH + "/request", new JSONObject(Map.of("email", email)), result -> {
            if (result.status != 202) throw ApiClient.invalidResponse();
            return null;
        }, callback);
    }

    public Request verify(String email, String code, Callback<String> callback) {
        return auth.postGuest(PATH + "/verify", new JSONObject(Map.of("email", email, "code", code)), result -> {
            if (result.status != 200) throw ApiClient.invalidResponse();
            var proof = new JSONObject(result.text).optString("resetToken");
            if (!proof.matches("[A-Za-z0-9_-]{43}")) throw ApiClient.invalidResponse();
            return proof;
        }, callback);
    }

    public Request complete(String email, String proof, String password, Callback<Void> callback) {
        return auth.postGuest(PATH + "/complete", new JSONObject(Map.of("email", email, "resetToken", proof,
                "password", password)), result -> {
            if (result.status != 204) throw ApiClient.invalidResponse();
            return null;
        }, callback);
    }
}
