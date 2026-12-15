package stu.edu.vn.improveyoureng.ui.ai;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;
import java.util.function.Consumer;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.ui.flashcard.TtsHelper;

public final class AiScreenFragment extends Fragment {
    private AiViewModel model;
    private TtsHelper tts;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Runnable countdown;

    static AiScreenFragment forScreen(AiViewModel.Screen screen) {
        var fragment = new AiScreenFragment();
        var args = new Bundle();
        args.putString("screen", screen.name());
        fragment.setArguments(args);
        return fragment;
    }

    @Override public View onCreateView(@NonNull android.view.LayoutInflater inflater,
                                       @Nullable android.view.ViewGroup container, @Nullable Bundle state) {
        int layout;
        switch (screen()) {
            case RESULT: layout = R.layout.fragment_ai_result; break;
            case PRACTICE: layout = R.layout.fragment_ai_practice; break;
            case FEEDBACK: layout = R.layout.fragment_ai_feedback; break;
            case ERROR: layout = R.layout.fragment_ai_error; break;
            default: layout = R.layout.fragment_ai_lookup;
        }
        return inflater.inflate(layout, container, false);
    }

    private AiViewModel.Screen screen() {
        return AiViewModel.Screen.valueOf(requireArguments().getString("screen"));
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle saved) {
        model = ((AiFragment) requireParentFragment()).model();
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.ai_heading), true);
        View back = view.findViewById(R.id.ai_back);
        if (back != null) back.setOnClickListener(v -> model.back());
        MaterialButtonToggleGroup modes = view.findViewById(R.id.ai_modes);
        if (modes != null) {
            // The toggle group forces single-line labels when attaching its buttons.
            for (int i = 0; i < modes.getChildCount(); i++) {
                MaterialButton button = (MaterialButton) modes.getChildAt(i);
                button.setSingleLine(false);
                button.setMaxLines(2);
                button.setEllipsize(null);
            }
            boolean practice = screen() == AiViewModel.Screen.PRACTICE || screen() == AiViewModel.Screen.FEEDBACK;
            modes.check(practice ? R.id.ai_mode_practice : R.id.ai_mode_lookup);
            modes.addOnButtonCheckedListener((group, checked, active) -> {
                if (active) model.show(checked == R.id.ai_mode_lookup
                        ? AiViewModel.Screen.LOOKUP : AiViewModel.Screen.PRACTICE);
            });
            model.loading.observe(getViewLifecycleOwner(), busy -> {
                for (int i = 0; i < modes.getChildCount(); i++) modes.getChildAt(i).setEnabled(!busy);
            });
        }
        switch (screen()) {
            case RESULT: result(view); break;
            case PRACTICE: form(view, true); break;
            case FEEDBACK: feedback(view); break;
            case ERROR: error(view); break;
            default: form(view, false);
        }
    }

    private void form(View view, boolean practice) {
        EditText input = view.findViewById(practice ? R.id.ai_sentence_input : R.id.ai_word_input);
        TextInputLayout field = view.findViewById(practice ? R.id.ai_sentence_input_field : R.id.ai_word_input_field);
        View submit = view.findViewById(R.id.ai_submit);
        input.setText(practice ? model.sentenceDraft : model.lookupDraft);
        onEdit(input, value -> {
            field.setError(null);
            if (practice) model.sentenceDraft = value;
            else model.lookupDraft = value;
        });
        if (!practice) {
            for (int id : new int[]{ R.id.ai_example_confident, R.id.ai_example_achieve, R.id.ai_example_develop }) {
                TextView chip = view.findViewById(id);
                chip.setOnClickListener(v -> input.setText(chip.getText()));
            }
            input.setOnEditorActionListener((v, action, event) -> {
                if (action != EditorInfo.IME_ACTION_SEARCH) return false;
                submit.performClick();
                return true;
            });
        }
        submit.setOnClickListener(v -> {
            if (practice ? !AiInput.validSentence(model.sentenceDraft) : !AiInput.validWord(model.lookupDraft)) {
                field.setError(getString(practice ? R.string.ai_invalid_sentence : R.string.ai_invalid_word));
                input.requestFocus();
            } else {
                hideKeyboard(input);
                if (practice) model.practice();
                else model.lookup();
            }
        });
        if (practice && model.focusSentence) {
            model.focusSentence = false;
            input.post(() -> {
                if (getView() != view) return;
                input.requestFocus();
                var bounds = new Rect();
                input.getDrawingRect(bounds);
                var scroll = (NestedScrollView) view;
                scroll.offsetDescendantRectToMyCoords(input, bounds);
                scroll.scrollTo(0, bounds.top - scroll.getPaddingTop());
            });
        }
        model.loading.observe(getViewLifecycleOwner(), busy -> {
            submit.setEnabled(!busy);
            input.setEnabled(!busy);
            if (!practice) {
                view.findViewById(R.id.ai_example_confident).setEnabled(!busy);
                view.findViewById(R.id.ai_example_achieve).setEnabled(!busy);
                view.findViewById(R.id.ai_example_develop).setEnabled(!busy);
            }
            view.findViewById(R.id.ai_loading).setVisibility(busy ? View.VISIBLE : View.GONE);
        });
    }

    private void result(View view) {
        var result = model.result;
        if (result == null) return;
        var word = result.entry;
        text(view, R.id.ai_result_word, word.word);
        text(view, R.id.ai_meaning, word.meaningVi);
        text(view, R.id.ai_context, result.contextVi);
        text(view, R.id.ai_nuance_text, result.nuanceVi);
        text(view, R.id.ai_example_en, word.exampleEn);
        text(view, R.id.ai_example_vi, word.exampleVi);
        view.findViewById(R.id.ai_practice_result).setOnClickListener(v -> model.show(AiViewModel.Screen.PRACTICE));
        var speak = view.findViewById(R.id.ai_speak);
        speak.setEnabled(false);
        var app = (TopicApplication) requireActivity().getApplication();
        tts = app.createTtsHelper(status -> {
            speak.setEnabled(status == TtsHelper.Status.READY || status == TtsHelper.Status.PLAYBACK_ERROR);
            if (status == TtsHelper.Status.UNAVAILABLE || status == TtsHelper.Status.PLAYBACK_ERROR) {
                Snackbar.make(view, R.string.tts_unavailable, Snackbar.LENGTH_SHORT).show();
            }
        });
        speak.setOnClickListener(v -> tts.speak(word.word));
        MaterialButton save = view.findViewById(R.id.ai_save);
        save.setOnClickListener(v -> model.save());
        model.saveState.observe(getViewLifecycleOwner(), state -> {
            save.setEnabled(!state.pending && !state.saved);
            save.setText(state.pending ? R.string.ai_saving : state.saved ? R.string.ai_saved : R.string.ai_save);
            TextView error = view.findViewById(R.id.ai_save_error);
            error.setVisibility(state.error == null ? View.GONE : View.VISIBLE);
            if (state.error != null) error.setText("NOT_FOUND".equals(state.error.code)
                    ? getString(R.string.ai_word_no_longer_available) : state.error.message);
        });
    }

    private void feedback(View view) {
        var feedback = model.feedback;
        if (feedback == null) return;
        text(view, R.id.ai_original, feedback.originalSentence);
        boolean hasErrors = !feedback.issues.isEmpty();
        text(view, R.id.ai_status, getString(hasErrors ? R.string.ai_spelling_errors : R.string.ai_spelling_correct));
        view.findViewById(R.id.ai_correction).setVisibility(hasErrors ? View.VISIBLE : View.GONE);
        text(view, R.id.ai_suggested, feedback.suggestedSentence);
        text(view, R.id.ai_translation, feedback.translationVi);
        text(view, R.id.ai_comment, feedback.commentVi);
        LinearLayout issues = view.findViewById(R.id.ai_issue_list);
        for (var issue : feedback.issues) {
            View row = getLayoutInflater().inflate(R.layout.item_ai_issue, issues, false);
            text(row, R.id.ai_issue_type, getString(R.string.ai_issue_fragment,
                    getString(R.string.ai_spelling), issue.fragment));
            text(row, R.id.ai_issue_explanation, issue.explanationVi);
            issues.addView(row);
        }
        view.findViewById(R.id.ai_copy).setOnClickListener(v -> {
            var clipboard = requireContext().getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.ai_suggested_sentence), feedback.suggestedSentence));
            Snackbar.make(view, R.string.ai_copied, Snackbar.LENGTH_SHORT).show();
        });
        view.findViewById(R.id.ai_edit).setOnClickListener(v -> model.editSentence());
        view.findViewById(R.id.ai_another).setOnClickListener(v -> model.startNewSentence());
    }

    private void error(View view) {
        if (model.error == null) return;
        MaterialButton retry = view.findViewById(R.id.ai_retry);
        retry.setOnClickListener(v -> model.retry());
        countdown = new Runnable() {
            @Override public void run() {
                if (getView() != view) return;
                text(view, R.id.ai_error_message, model.error.message);
                int wait = model.waitSeconds();
                boolean loading = Boolean.TRUE.equals(model.loading.getValue());
                retry.setEnabled(!loading && wait == 0);
                retry.setText(wait == 0 ? getString(R.string.ai_retry) : getResources().getQuantityString(R.plurals.ai_wait_retry, wait, wait));
                view.findViewById(R.id.ai_loading).setVisibility(loading ? View.VISIBLE : View.GONE);
                if (wait > 0 && isResumed()) main.postDelayed(this, 1000);
            }
        };
        model.loading.observe(getViewLifecycleOwner(), busy -> {
            main.removeCallbacks(countdown);
            countdown.run();
        });
    }

    @Override public void onResume() {
        super.onResume();
        if (screen() == AiViewModel.Screen.RESULT && model.screen.getValue() == AiViewModel.Screen.RESULT) model.refreshSaved();
        if (countdown != null) {
            main.removeCallbacks(countdown);
            countdown.run();
        }
    }

    @Override public void onPause() {
        if (countdown != null) main.removeCallbacks(countdown);
        if (tts != null) tts.stop();
        super.onPause();
    }

    @Override public void onDestroyView() {
        if (countdown != null) {
            main.removeCallbacks(countdown);
            countdown = null;
        }
        if (tts != null) {
            tts.close();
            tts = null;
        }
        super.onDestroyView();
    }

    private static void hideKeyboard(EditText input) {
        input.getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
    }

    private static void text(View view, int id, CharSequence text) {
        ((TextView) view.findViewById(id)).setText(text);
    }

    private static void onEdit(EditText input, Consumer<String> changed) {
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable text) { changed.accept(text.toString()); }
        });
    }
}
