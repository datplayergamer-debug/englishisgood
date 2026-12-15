package stu.edu.vn.improveyoureng.ui.profile;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import stu.edu.vn.improveyoureng.R;
import stu.edu.vn.improveyoureng.ui.daily.EarnedXpCard;
import stu.edu.vn.improveyoureng.ui.common.LoadState;
import stu.edu.vn.improveyoureng.TopicApplication;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.ui.auth.AuthActivity;
import stu.edu.vn.improveyoureng.ui.history.AttemptHistoryActivity;
import stu.edu.vn.improveyoureng.ui.items.ItemShopActivity;

public final class ProfileFragment extends Fragment {
    private ProfileViewModel model;
    private final androidx.activity.result.ActivityResultLauncher<Intent> editProfile =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Intent profile = result.getData();
                    String name = profile.getStringExtra(EditProfileActivity.NAME);
                    if (name != null) model.updated(profile.getLongExtra(EditProfileActivity.OWNER, -1),
                            name, profile.getStringExtra(EditProfileActivity.AVATAR_URL),
                            profile.getByteArrayExtra(EditProfileActivity.PHOTO));
                }
            });

    public ProfileFragment() { super(R.layout.fragment_profile); }

    @Override public void onViewCreated(View view, Bundle saved) {
        TopicApplication app = (TopicApplication) requireActivity().getApplication();
        EarnedXpCard.bind(view, getViewLifecycleOwner(), app);
        AuthRepository auth = app.getAuthRepository();
        model = new ViewModelProvider(this).get(ProfileViewModel.class);
        View edit = view.findViewById(R.id.profile_edit);
        View retry = view.findViewById(R.id.retry_button);
        TextView name = view.findViewById(R.id.profile_name);
        TextView email = view.findViewById(R.id.profile_email);
        ImageView avatar = view.findViewById(R.id.profile_avatar);

        edit.setOnClickListener(button -> {
            ProfileViewModel.State state = model.state().getValue();
            if (state.profile != null) {
                editProfile.launch(EditProfileActivity.intent(requireContext(), state.profile, state.avatar));
            }
        });
        retry.setOnClickListener(button -> model.load(auth));
        view.findViewById(R.id.profile_password).setOnClickListener(button ->
                startActivity(new Intent(requireContext(), ChangePasswordActivity.class)));
        view.findViewById(R.id.open_attempt_history).setOnClickListener(button -> {
            long owner = app.currentUserId();
            if (owner > 0) startActivity(AttemptHistoryActivity.intent(requireContext(), owner));
        });
        view.findViewById(R.id.profile_item_shop).setOnClickListener(button -> {
            long owner = app.currentUserId();
            if (owner > 0) startActivity(ItemShopActivity.intent(requireContext(), owner));
        });
        view.findViewById(R.id.logout_button).setOnClickListener(button -> {
            button.setEnabled(false);
            auth.logout(new AuthRepository.Callback<String>() {
                @Override public void onSuccess(String message) {
                    Toast.makeText(app, message, Toast.LENGTH_LONG).show();
                }

                @Override public void onError(ApiError error) {
                    Toast.makeText(app, error.message, Toast.LENGTH_LONG).show();
                }
            });
            startActivity(AuthActivity.fresh(requireContext()));
            requireActivity().finish();
        });

        model.state().observe(getViewLifecycleOwner(), state -> {
            UserProfile profile = state.profile;
            boolean loaded = profile != null;
            edit.setEnabled(loaded);
            name.setText(loaded ? profile.displayName : "");
            email.setText(loaded ? profile.email : "");
            AvatarPhoto.show(avatar, state.avatar);
            view.findViewById(R.id.profile_card).setVisibility(loaded ? View.VISIBLE : View.GONE);
            LoadState.render(view, !loaded && state.error == null, state.error);
        });
    }

    @Override public void onResume() {
        super.onResume();
        model.start(((TopicApplication) requireActivity().getApplication()).getAuthRepository());
    }
}
