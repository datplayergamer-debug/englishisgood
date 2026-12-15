package stu.edu.vn.improveyoureng.ui.items;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import java.text.NumberFormat;
import java.util.Locale;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.badges.BadgesActivity;
import stu.edu.vn.improveyoureng.ui.daily.PointHistoryActivity;

public final class ItemShopActivity extends AppCompatActivity {
    private final NumberFormat points = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
    private ItemShopViewModel model;

    public static Intent intent(Context context, long owner) {
        return ItemScreen.intent(context, ItemShopActivity.class, owner);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!ItemScreen.prepare(this, R.layout.activity_item_shop)) return;
        model = ItemScreen.model(this);
        model.state.observe(this, this::render);
        findViewById(R.id.item_buy).setOnClickListener(v -> model.purchase());
        findViewById(R.id.retry_button).setOnClickListener(v -> {
            if (model.state.getValue().pending) model.purchase();
            else model.load();
        });
        findViewById(R.id.item_inventory).setOnClickListener(v ->
                startActivity(ItemScreen.intent(this, ItemInventoryActivity.class, ItemScreen.owner(this))));
        findViewById(R.id.item_badges).setOnClickListener(v ->
                startActivity(BadgesActivity.intent(this, ItemScreen.owner(this))));
        findViewById(R.id.item_history).setOnClickListener(v ->
                startActivity(PointHistoryActivity.intent(this, ItemScreen.owner(this))));
    }

    @Override protected void onResume() {
        super.onResume();
        if (model != null) model.load();
    }

    private void render(ItemShopViewModel.State state) {
        boolean ready = ItemScreen.render(this, state, false);
        TextView balance = findViewById(R.id.item_balance);
        balance.setVisibility(ready ? View.VISIBLE : View.GONE);
        if (!ready) return;
        var stock = state.stock;
        balance.setText(getString(R.string.item_balance, points.format(stock.balance)));
        ((TextView) findViewById(R.id.item_price)).setText(getString(R.string.item_price, points.format(stock.price)));
        MaterialButton buy = findViewById(R.id.item_buy);
        buy.setText(state.pending ? getString(R.string.item_retry_purchase) : getString(R.string.item_buy, points.format(stock.price)));
        boolean full = stock.quantity >= stock.capacity;
        boolean insufficient = stock.balance < stock.price;
        buy.setEnabled(!state.busy && (state.pending || (stock.available && !full && !insufficient)));

        String message = null;
        if (state.pending && !state.busy) message = getString(R.string.item_purchase_pending);
        else if (state.purchased) message = getString(R.string.item_purchase_success);
        else if (!stock.available) message = getString(R.string.item_unavailable);
        else if (full) message = getString(R.string.item_limit, stock.capacity);
        else if (insufficient) message = getString(R.string.item_insufficient, points.format(stock.price - stock.balance));

        TextView feedback = findViewById(R.id.item_feedback);
        feedback.setText(message);
        feedback.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }
}
