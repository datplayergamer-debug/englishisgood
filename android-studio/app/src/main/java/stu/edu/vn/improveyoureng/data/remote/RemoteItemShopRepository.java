package stu.edu.vn.improveyoureng.data.remote;

import org.json.JSONException;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.ItemStock;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class RemoteItemShopRepository {
    private static final String SHOP = "/me/item-shop";
    private final RemoteAuthRepository auth;

    public RemoteItemShopRepository(RemoteAuthRepository auth) {
        this.auth = auth;
    }

    public Request current(long owner, Callback<ItemStock> callback) {
        return call(owner, "POST", SHOP + "/snapshot", callback);
    }

    public Request purchase(long owner, String id, int expectedPrice, Callback<ItemStock> callback) {
        String price = expectedPrice > 0 ? "?expectedPrice=" + expectedPrice : "";
        return call(owner, "PUT", SHOP + "/streak-freeze/purchases/" + id + price, callback);
    }

    private Request call(long owner, String method, String path, Callback<ItemStock> callback) {
        return auth.accountContent(owner, method, path, null, () -> true, response -> {
            if (response.status != 200) throw ApiClient.invalidResponse();
            try {
                JSONObject body = new JSONObject(response.text);
                long balance = ContentJson.integer(body, "balance");
                int quantity = Math.toIntExact(ContentJson.integer(body, "quantity"));
                int price = Math.toIntExact(ContentJson.integer(body, "price"));
                int capacity = Math.toIntExact(ContentJson.integer(body, "capacity"));
                if (balance < 0 || quantity < 0 || price <= 0 || capacity <= 0) {
                    throw ApiClient.invalidResponse();
                }
                return new ItemStock(balance, quantity, price, capacity, body.optBoolean("available", true));
            } catch (JSONException | ArithmeticException ex) {
                throw ApiClient.invalidResponse();
            }
        }, callback);
    }
}
