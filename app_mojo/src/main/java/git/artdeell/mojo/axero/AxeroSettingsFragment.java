package git.artdeell.mojo.axero;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import git.artdeell.mojo.prefs.screens.LauncherPreferenceFragment;
import git.artdeell.mojo.rust.AxeroMode;
import git.artdeell.mojo.rust.RustSettingsFragment;

/**
 * Settings with Java (Mojo) and Rust side by side: two buttons at the top,
 * tapping one switches the settings shown below it.
 */
public class AxeroSettingsFragment extends Fragment {
    public static final String TAG = "AxeroSettingsFragment";
    private static final int CONTAINER_ID = 0x41584552; // "AXER"

    private Button mJavaTab;
    private Button mRustTab;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0A1F16);

        LinearLayout tabs = new LinearLayout(requireContext());
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        mJavaTab = tabButton("Java Settings (Mojo)");
        mRustTab = tabButton("Rust Settings");
        tabs.addView(mJavaTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(mRustTab, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(tabs);

        FrameLayout frame = new FrameLayout(requireContext());
        frame.setId(CONTAINER_ID);
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));

        mJavaTab.setOnClickListener(v -> showTab(false));
        mRustTab.setOnClickListener(v -> showTab(true));
        showTab(AxeroMode.isRust(requireContext()));
        return root;
    }

    private Button tabButton(String label) {
        Button button = new Button(requireContext());
        button.setText(label);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        return button;
    }

    private void showTab(boolean rust) {
        AxeroMode.setMode(requireContext(), rust ? AxeroMode.MODE_RUST : AxeroMode.MODE_JAVA);
        mJavaTab.setAlpha(rust ? 0.55f : 1.0f);
        mRustTab.setAlpha(rust ? 1.0f : 0.55f);
        Fragment fragment = rust ? new RustSettingsFragment()
                : new LauncherPreferenceFragment();
        getChildFragmentManager().beginTransaction()
                .replace(CONTAINER_ID, fragment)
                .commitNowAllowingStateLoss();
    }
}
