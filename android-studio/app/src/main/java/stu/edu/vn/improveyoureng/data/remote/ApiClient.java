package stu.edu.vn.improveyoureng.data.remote;

import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.BuildConfig;
import stu.edu.vn.improveyoureng.data.model.ApiError;

final class ApiClient {
    private static final int AUTH_LIMIT = 64 * 1024;
    private static final int CONTENT_LIMIT = 16 * 1024 * 1024;
    private final String baseUrl;

    ApiClient(String baseUrl) { this.baseUrl = baseUrl; }

    JSONObject call(String method, String path, JSONObject body, String access) throws Failure {
        Response response = request(method, path, body, access, AUTH_LIMIT);
        try {
            return response.status == 204 ? new JSONObject() : new JSONObject(response.text);
        } catch (JSONException ex) {
            throw invalidResponse();
        }
    }

    Response content(String method, String path, String access) throws Failure {
        return content(method, path, null, access);
    }

    Response content(String method, String path, JSONObject body, String access) throws Failure {
        return request(method, path, body, access, CONTENT_LIMIT);
    }

    private Response request(String method, String path, JSONObject body, String access, int limit) throws Failure {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(path.startsWith("/ai/") ? 20000 : 10000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            // Avoid stale pooled sockets when exchanging one-time refresh tokens.
            connection.setRequestProperty("Connection", "close");
            if (access != null) connection.setRequestProperty("Authorization", "Bearer " + access);
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
            }
            int status = connection.getResponseCode();
            if (status == 204) return new Response(status, "");
            if (status >= 200 && status < 300) {
                return new Response(status, read(connection.getInputStream(), limit));
            }
            JSONObject error;
            try {
                error = new JSONObject(read(connection.getErrorStream(), AUTH_LIMIT));
            } catch (IOException | JSONException | Failure ex) {
                error = new JSONObject();
            }
            throw new Failure(status, new ApiError(error.optString("code", status == 403 ? "FORBIDDEN" : "SERVICE_UNAVAILABLE"),
                    error.optString("message", status == 403 ? "Bạn không có quyền thực hiện thao tác này."
                            : "Máy chủ chưa sẵn sàng. Vui lòng thử lại."),
                    status == 429 ? retryAfter(connection.getHeaderField("Retry-After")) : 0));
        } catch (IOException ex) {
            if (BuildConfig.DEBUG) Log.w("ApiClient", "Request failed: " + ex.getClass().getSimpleName());
            throw networkFailure();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static int retryAfter(String value) {
        try {
            return Math.max(0, Integer.parseInt(value));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    static Failure networkFailure() {
        return new Failure(0, new ApiError("NETWORK_ERROR", "Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại."));
    }

    private static String read(InputStream stream, int limit) throws IOException, Failure {
        if (stream == null) return "";
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (out.size() + count > limit) {
                    // shortcut: cap unpaged responses on the device, add pagination if lists approach this limit.
                    throw new Failure(0, new ApiError("RESPONSE_TOO_LARGE", "Danh sách từ máy chủ quá lớn."));
                }
                out.write(buffer, 0, count);
            }
            return out.toString("UTF-8");
        }
    }

    static Failure invalidResponse() {
        return new Failure(0, new ApiError("INVALID_RESPONSE", "Máy chủ trả dữ liệu không hợp lệ. Vui lòng thử lại."));
    }

    static final class Response {
        final int status;
        final String text;
        Response(int status, String text) { this.status = status; this.text = text; }
    }

    static final class Failure extends Exception {
        final int status;
        final ApiError error;
        Failure(int status, ApiError error) { this.status = status; this.error = error; }
    }
}
