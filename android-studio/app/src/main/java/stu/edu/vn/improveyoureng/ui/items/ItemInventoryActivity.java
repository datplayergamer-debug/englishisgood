package stu.edu.vn.improveyoureng.ui.items;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import stu.edu.vn.improveyoureng.R;

public final class ItemInventoryActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!ItemScreen.prepare(this, R.layout.activity_item_inventory)) return;
        var model = ItemScreen.model(this);
        model.state.observe(this, value -> ItemScreen.render(this, value, true));
        findViewById(R.id.retry_button).setOnClickListener(v -> model.load());
        findViewById(R.id.item_rules).setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.item_rules)
                .setMessage(R.string.item_rules_body)
                .setPositiveButton(android.R.string.ok, null)
                .show());
        model.load();
    }
}
