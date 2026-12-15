package stu.edu.vn.improveyoureng.ui.notebook;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.IntentCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.button.MaterialButton;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.AiWord;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository.Callback;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository.Request;

public final class AiWordDetailActivity extends AppCompatActivity {
    private static final String WORD = "snapshot";
    private Request removal;

    static Intent intent(Context context, AiWord word) {
        return new Intent(context, AiWordDetailActivity.class).putExtra(WORD, word);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        AiWord word = IntentCompat.getSerializableExtra(getIntent(), WORD, AiWord.class);
        if (word == null) {
            finish();
            return;
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_ai_word_detail);
        View root = findViewById(R.id.ai_scroll);
        int horizontal = root.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets system = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(horizontal + system.left, system.top, horizontal + system.right, system.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.setAccessibilityHeading(findViewById(R.id.ai_heading), true);
        findViewById(R.id.ai_back).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.ai_result_word)).setText(word.word);
        ((TextView) findViewById(R.id.ai_meaning)).setText(word.meaningVi);
        ((TextView) findViewById(R.id.ai_example_en)).setText(word.exampleEn);
        ((TextView) findViewById(R.id.ai_example_vi)).setText(word.exampleVi);
        MaterialButton remove = findViewById(R.id.ai_remove);
        TextView message = findViewById(R.id.ai_save_error);
        remove.setOnClickListener(v -> {
            remove.setEnabled(false);
            remove.setText(R.string.ai_removing);
            message.setVisibility(View.GONE);
            var repository = ((TopicApplication) getApplication()).getAiRepository();
            removal = repository.remove(word, new Callback<Void>() {
                @Override public void onSuccess(Void ignored) { finish(); }

                @Override public void onError(ApiError error) {
                    message.setText(error.message);
                    message.setVisibility(View.VISIBLE);
                    remove.setEnabled(true);
                    remove.setText(R.string.ai_remove);
                }
            });
        });
    }

    @Override protected void onDestroy() {
        if (removal != null) removal.cancel();
        super.onDestroy();
    }
}
