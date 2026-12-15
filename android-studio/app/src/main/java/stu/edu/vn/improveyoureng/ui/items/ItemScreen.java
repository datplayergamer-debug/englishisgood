package stu.edu.vn.improveyoureng.ui.items;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.common.LoadState;

final class ItemScreen {
    private static final String OWNER = "itemOwner";

    static Intent intent(Context context, Class<?> screen, long owner) {
        return new Intent(context, screen).putExtra(OWNER, owner);
    }

    static long owner(AppCompatActivity screen) {
        return screen.getIntent().getLongExtra(OWNER, 0);
    }

    static boolean prepare(AppCompatActivity screen, int layout) {
        long owner = owner(screen);
        if (owner <= 0 || ((TopicApplication) screen.getApplication()).currentUserId() != owner) {
            screen.finish();
            return false;
        }
        EdgeToEdge.enable(screen);
        screen.setContentView(layout);
        ScrollView scroll = screen.findViewById(R.id.item_scroll);
        scroll.setSmoothScrollingEnabled(false);
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (view, insets) -> {
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        ViewCompat.setAccessibilityHeading(screen.findViewById(R.id.item_title), true);
        screen.findViewById(R.id.item_back).setOnClickListener(v -> screen.finish());
        return true;
    }

    static ItemShopViewModel model(AppCompatActivity screen) {
        var app = (TopicApplication) screen.getApplication();
        return new ViewModelProvider(screen, new ViewModelProvider.Factory() {
            @Override public <M extends ViewModel> M create(Class<M> type) {
                return type.cast(new ItemShopViewModel(app.getItemShopRepository(),
                        app.getSharedPreferences("item_purchases", Context.MODE_PRIVATE), owner(screen)));
            }
        }).get(ItemShopViewModel.class);
    }

    static boolean render(AppCompatActivity screen, ItemShopViewModel.State state, boolean inventory) {
        LoadState.render(screen.findViewById(R.id.item_scroll), state.busy && state.stock == null, state.error);
        View retry = screen.findViewById(R.id.retry_button);
        ((TextView) retry).setText(!inventory && state.pending ? R.string.item_retry_purchase : R.string.retry);
        screen.findViewById(R.id.item_stock).setVisibility(state.stock == null ? View.GONE : View.VISIBLE);
        if (state.stock == null) return false;
        ((TextView) screen.findViewById(R.id.item_quantity)).setText(screen.getString(
                R.string.item_quantity, state.stock.quantity, state.stock.capacity));
        return true;
    }
}
