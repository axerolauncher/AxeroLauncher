package git.artdeell.mojo.fragments;

import static git.artdeell.mojo.Tools.openPath;
import static git.artdeell.mojo.Tools.shareLog;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.ProgressLayout;
import com.kdt.mcgui.mcVersionSpinner;

import git.artdeell.mojo.CustomControlsActivity;
import git.artdeell.mojo.rust.AxeroMode;
import git.artdeell.mojo.rust.RustEditionActivity;
import git.artdeell.mojo.axero.HotspotMultiplayerActivity;
import git.artdeell.mojo.axero.TikTokLiveActivity;
import git.artdeell.mojo.R;

import git.artdeell.mojo.Tools;
import git.artdeell.mojo.contracts.OpenDocumentWithExtension;
import git.artdeell.mojo.extra.ExtraConstants;
import git.artdeell.mojo.extra.ExtraCore;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.utils.FileUtils;

import java.io.File;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private mcVersionSpinner mVersionSpinner;

    private final ActivityResultLauncher<Object> mModInstallerLauncher =
            registerForActivityResult(new OpenDocumentWithExtension("jar"), (data)->{
                if(data != null) Tools.launchModInstaller(requireContext(), data);
            });

    public MainMenuFragment(){
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Button mNewsButton = view.findViewById(R.id.news_button);
        Button mDiscordButton = view.findViewById(R.id.social_media_button);
        Button mCustomControlButton = view.findViewById(R.id.custom_control_button);
        Button mInstallJarButton = view.findViewById(R.id.install_jar_button);
        Button mShareLogsButton = view.findViewById(R.id.share_logs_button);
        Button mOpenDirectoryButton = view.findViewById(R.id.open_files_button);
        Button mRustEditionButton = view.findViewById(R.id.rust_edition_button);

        ImageButton mEditProfileButton = view.findViewById(R.id.edit_profile_button);
        Button mPlayButton = view.findViewById(R.id.play_button);
        mVersionSpinner = view.findViewById(R.id.mc_version_spinner);

        mNewsButton.setOnClickListener(v -> Tools.openURL(requireActivity(), Tools.URL_HOME));
        mDiscordButton.setOnClickListener(v -> Tools.openURL(requireActivity(), getString(R.string.social_media_invite)));
        mCustomControlButton.setOnClickListener(v -> startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        mInstallJarButton.setOnClickListener(v -> runInstallerWithConfirmation());
        mEditProfileButton.setOnClickListener(v -> mVersionSpinner.openProfileEditor(requireActivity()));

        // Java Mode / Rust Mode switch: Mojo UI stays, settings differ per mode.
        Button mJavaModeButton = view.findViewById(R.id.java_mode_button);
        Button mRustModeButton = view.findViewById(R.id.rust_mode_button);
        android.widget.TextView modeSubtitle = view.findViewById(R.id.mode_subtitle);
        Runnable refreshMode = () -> {
            boolean rust = AxeroMode.isRust(requireContext());
            // Vertical UI: selected mode is filled (emerald Java, orange
            // Rust), the other stays a dark card. PLAY follows the accent.
            mJavaModeButton.setBackgroundResource(rust
                    ? R.drawable.axero_btn_dark : R.drawable.axero_btn_emerald);
            mJavaModeButton.setTextColor(rust ? 0xFFFFFFFF : 0xFF06231B);
            mRustModeButton.setBackgroundResource(rust
                    ? R.drawable.axero_btn_rust : R.drawable.axero_btn_dark);
            mRustModeButton.setTextColor(rust ? 0xFF2A1200 : 0xFFFFFFFF);
            mPlayButton.setBackgroundResource(rust
                    ? R.drawable.axero_btn_rust : R.drawable.axero_btn_emerald);
            mPlayButton.setTextColor(rust ? 0xFF2A1200 : 0xFF06231B);
            if (modeSubtitle != null) {
                modeSubtitle.setText(rust ? "Rust Edition" : "Java Edition");
            }
            mRustEditionButton.setVisibility(rust ? View.VISIBLE : View.GONE);
            mVersionSpinner.setVisibility(rust ? View.INVISIBLE : View.VISIBLE);
            mEditProfileButton.setVisibility(rust ? View.INVISIBLE : View.VISIBLE);
        };
        mJavaModeButton.setOnClickListener(v -> {
            AxeroMode.setMode(requireContext(), AxeroMode.MODE_JAVA);
            refreshMode.run();
        });
        mRustModeButton.setOnClickListener(v -> {
            AxeroMode.setMode(requireContext(), AxeroMode.MODE_RUST);
            refreshMode.run();
        });
        refreshMode.run();

        mPlayButton.setOnClickListener(v -> {
            if (AxeroMode.isRust(requireContext())) {
                startActivity(RustEditionActivity.playIntent(requireContext()));
            } else {
                ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
            }
        });

        mShareLogsButton.setOnClickListener((v) -> shareLog(requireContext()));

        mOpenDirectoryButton.setOnClickListener((v)-> openGameDirectory(v.getContext()));
        mRustEditionButton.setOnClickListener(v -> startActivity(new Intent(requireContext(), RustEditionActivity.class)));
        Button mHotspotButton = view.findViewById(R.id.hotspot_button);
        mHotspotButton.setOnClickListener(v -> startActivity(new Intent(requireContext(), HotspotMultiplayerActivity.class)));
        Button mTikTokLiveButton = view.findViewById(R.id.tiktok_live_button);
        mTikTokLiveButton.setOnClickListener(v -> startActivity(new Intent(requireContext(), TikTokLiveActivity.class)));


        mNewsButton.setOnLongClickListener((v)->{
            Tools.swapFragment(requireActivity(), GamepadMapperFragment.class, GamepadMapperFragment.TAG, null);
            return true;
        });
    }

    private void openGameDirectory(Context context) {
        Instance instance = Instances.loadSelectedInstance();
        if(instance == null) {
            Toast.makeText(context, R.string.no_instance, Toast.LENGTH_LONG).show();
            return;
        }
        File gameDirectory = instance.getGameDirectory();
        if(FileUtils.ensureDirectorySilently(gameDirectory)) {
            openPath(context, gameDirectory, false);
        }else {
            Toast.makeText(context, R.string.gamedir_open_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        ExtraCore.setValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, true);
    }

    private void runInstallerWithConfirmation() {
        if(!ProgressLayout.ensureNoOngoingTasks(requireContext())) return;
        mModInstallerLauncher.launch(null);
    }
}
