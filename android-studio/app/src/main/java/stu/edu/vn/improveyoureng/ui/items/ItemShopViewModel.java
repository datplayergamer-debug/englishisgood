package stu.edu.vn.improveyoureng.ui.items;

import android.content.SharedPreferences;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.util.UUID;
import stu.edu.vn.improveyoureng.BuildConfig;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.ItemStock;
import stu.edu.vn.improveyoureng.data.remote.RemoteItemShopRepository;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

final class ItemShopViewModel extends ViewModel {
    static final class State {
        final ItemStock stock;
        final String error;
        final boolean busy, pending, purchased;

        State(ItemStock stock, String error, boolean busy, boolean pending, boolean purchased) {
            this.stock = stock;
            this.error = error;
            this.busy = busy;
            this.pending = pending;
            this.purchased = purchased;
        }
    }

    final MutableLiveData<State> state = new MutableLiveData<>();
    private final RemoteItemShopRepository repository;
    private final SharedPreferences pendingPurchases;
    private final long owner;
    private final String key;
    private Request request;

    ItemShopViewModel(RemoteItemShopRepository repository, SharedPreferences pendingPurchases, long owner) {
        this.repository = repository;
        this.pendingPurchases = pendingPurchases;
        this.owner = owner;
        key = BuildConfig.API_BASE_URL + "#" + owner;
    }

    void load() {
        if (request != null) return;
        state.setValue(new State(null, null, true, pending(), false));
        request = repository.current(owner, response(false));
    }

    void purchase() {
        if (request != null) return;
        State current = state.getValue();
        String id = pendingPurchases.getString(key, null);
        int expectedPrice = pendingPurchases.getInt(key + ":price", 0);
        if (id == null) {
            ItemStock stock = current == null ? null : current.stock;
            if (stock == null || !stock.available || stock.quantity >= stock.capacity || stock.balance < stock.price) return;
            id = UUID.randomUUID().toString();
            expectedPrice = stock.price;
            // Keep the same purchase ID after an ambiguous network failure or process restart.
            if (!pendingPurchases.edit().putString(key, id).putInt(key + ":price", expectedPrice).commit()) {
                pendingPurchases.edit().remove(key).remove(key + ":price").apply();
                state.setValue(new State(stock, "Chưa lưu được mã giao dịch. Vui lòng thử lại.", false, false, false));
                return;
            }
        }
        state.setValue(new State(current == null ? null : current.stock, null, true, true, false));
        request = repository.purchase(owner, id, expectedPrice, response(true));
    }

    private Callback<ItemStock> response(boolean purchase) {
        return new Callback<ItemStock>() {
            @Override public void onSuccess(ItemStock stock) {
                request = null;
                if (purchase) pendingPurchases.edit().remove(key).remove(key + ":price").apply();
                state.setValue(new State(stock, null, false, pending(), purchase));
            }

            @Override public void onError(ApiError error) {
                request = null;
                if (purchase && ("ITEM_LIMIT".equals(error.code) || "INSUFFICIENT_POINTS".equals(error.code)
                        || "ITEM_PRICE_CHANGED".equals(error.code) || "ITEM_UNAVAILABLE".equals(error.code))) {
                    pendingPurchases.edit().remove(key).remove(key + ":price").apply();
                }
                state.setValue(new State(null, error.message, false, pending(), false));
            }
        };
    }

    private boolean pending() {
        return pendingPurchases.contains(key);
    }

    @Override protected void onCleared() {
        if (request != null) request.cancel();
    }
}
