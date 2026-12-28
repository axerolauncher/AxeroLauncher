package git.artdeell.mojo.axero;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import git.artdeell.mojo.R;
import git.artdeell.mojo.prefs.screens.LauncherPreferenceFragment;
import git.artdeell.mojo.rust.AxeroMode;
import git.artdeell.mojo.rust.RustSettingsFragment;

/**
 * Vertical settings: title at the top, Java (Mojo) and Rust buttons side
 * by side below it, tapping one switches all settings shown underneath.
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
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);

        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.axero_bg_gradient);
        root.setPadding(pad, pad, pad, 0);

        TextView title = new TextView(requireContext());
        title.setText("Settings");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        LinearLayout tabs = new LinearLayout(requireContext());
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tabsParams = new LinearLayout.LayoutParams(-1, -2);
        tabsParams.topMargin = (int) (14 * density);
        tabsParams.bottomMargin = (int) (10 * density);
        mJavaTab = tabButton("Java Settings");
        mRustTab = tabButton("Rust Settings");
        LinearLayout.LayoutParams javaParams = new LinearLayout.LayoutParams(0, (int) (56 * density), 1);
        javaParams.rightMargin = (int) (6 * density);
        LinearLayout.LayoutParams rustParams = new LinearLayout.LayoutParams(0, (int) (56 * density), 1);
        rustParams.leftMargin = (int) (6 * density);
        tabs.addView(mJavaTab, javaParams);
        tabs.addView(mRustTab, rustParams);
        root.addView(tabs, tabsParams);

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
        button.setTextSize(16);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        return button;
    }

    private void showTab(boolean rust) {
        AxeroMode.setMode(requireContext(), rust ? AxeroMode.MODE_RUST : AxeroMode.MODE_JAVA);
        mJavaTab.setBackgroundResource(rust
                ? R.drawable.axero_btn_dark : R.drawable.axero_btn_emerald);
        mJavaTab.setTextColor(rust ? 0xFFFFFFFF : 0xFF06231B);
        mRustTab.setBackgroundResource(rust
                ? R.drawable.axero_btn_rust : R.drawable.axero_btn_dark);
        mRustTab.setTextColor(rust ? 0xFF2A1200 : 0xFFFFFFFF);
        Fragment fragment = rust ? new RustSettingsFragment()
                : new LauncherPreferenceFragment();
        getChildFragmentManager().beginTransaction()
                .replace(CONTAINER_ID, fragment)
                .commitNowAllowingStateLoss();
    }
}
