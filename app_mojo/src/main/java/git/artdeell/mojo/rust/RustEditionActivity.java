package git.artdeell.mojo.rust;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.FragmentActivity;

import java.util.Locale;

/**
 * Rust Mode play + settings.
 *
 * PLAY (EXTRA_AUTOPLAY) downloads/prepares the engine and launches the
 * game immediately — it does not open Rust settings first. No overlay /
 * display-over-other-apps permission is ever requested.
 *
 * The Rust engine (Starling, Android port of Horizon: Minecraft: Java
 * Edition 26.3 rewritten in Rust) is embedded in AxeroLauncher and runs
 * in Axero's own process - no separate app is installed or opened.
 *
 * Required Notice: Copyright The Starling contributors
 * (https://github.com/starling-client/starling)
 */
public class RustEditionActivity extends FragmentActivity {
    public static final String EXTRA_AUTOPLAY = "axero_rust_autoplay";

    /** Intent that downloads/prepares and plays right away. */
    public static Intent playIntent(Context context) {
        Intent intent = new Intent(context, RustEditionActivity.class);
        intent.putExtra(EXTRA_AUTOPLAY, true);
        return intent;
    }

    private TextView mStatus;
    private ProgressBar mProgress;
    private Button mPlayButton;
    private volatile boolean mPreparing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AxeroMode.setMode(this, AxeroMode.MODE_RUST);
        boolean autoplay = getIntent().getBooleanExtra(EXTRA_AUTOPLAY, false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0A1F16);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setTextColor(0xFFFFFFFF);
        title.setShadowLayer(3f, 0f, 1f, 0xAA000000);
        title.setText(autoplay ? "Rust Mode — downloading / preparing…"
                : "Rust Mode — Minecraft 26.3");
        title.setTextSize(20);
        root.addView(title);

        if (!autoplay) {
            FrameLayout frame = new FrameLayout(this);
            frame.setId(0x52555354); // "RUST"
            root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
            getSupportFragmentManager().beginTransaction()
                    .replace(frame.getId(), new RustSettingsFragment())
                    .commitNowAllowingStateLoss();
        }

        mStatus = new TextView(this);
        mStatus.setTextColor(0xFFB7E4C7);
        root.addView(mStatus);
        mProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        mProgress.setMax(100);
        mProgress.setVisibility(ProgressBar.GONE);
        root.addView(mProgress);

        mPlayButton = new Button(this);
        mPlayButton.setText("PLAY RUST EDITION");
        mPlayButton.setOnClickListener(v -> prepareAndPlay());
        root.addView(mPlayButton);

        setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        updateStatus();
        if (autoplay) prepareAndPlay();
    }

    private void updateStatus() {
        RustEngineManager.EngineBuild build = RustEngineManager.pickBuild();
        String abi = build == null ? "unsupported CPU" : build.abi;
        String state;
        if (RustEngineManager.isReady(this)) {
            state = "ready inside Axero";
        } else if (RustEngineManager.isBundled(this)) {
            state = "bundled in this APK, first play prepares it";
        } else {
            state = "first play downloads it into Axero storage ("
                    + (build == null ? "?" : String.format(Locale.US, "%.0f MB", build.sizeBytes / 1e6))
                    + "), no separate app";
        }
        mStatus.setText("Engine: Starling v" + RustEngineManager.ENGINE_VERSION
                + " (" + abi + ") — " + state
                + "\nGraphics API: " + apiLabel(AxeroMode.rustGraphicsApi(this))
                + " (OpenGL ES " + RustGraphicsConfig.glEsVersion(this)
                + ", Vulkan " + (RustGraphicsConfig.hasVulkan(this) ? "yes" : "no") + ")"
                + "\nFirst start prepares game files (~2 GB free space, "
                + "Wi-Fi recommended).");
    }

    private void prepareAndPlay() {
        if (mPreparing) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Toast.makeText(this, "Rust Mode needs Android 9+ for the embedded engine",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String api = AxeroMode.rustGraphicsApi(this);
        String problem = RustGraphicsConfig.checkProblem(this, api);
        if (problem != null) {
            mStatus.setText(problem);
            Toast.makeText(this, problem, Toast.LENGTH_LONG).show();
            return;
        }
        // Write the engine's graphics choice (OpenGL ES 3.2 default for
        // PowerVR) before download/launch so there is no black screen.
        RustGraphicsConfig.apply(this, api);
        // Pre-create profile + offline account so PLAY goes straight
        // to the game instead of a second launcher/setup screen.
        RustDirectLaunch.prepareProfile(this);
        if (!RustDirectLaunch.isGamePrepared(this)) {
            mStatus.setText("First Rust start only: the engine downloads "
                    + "the Minecraft 26.3 game files (~2 GB free, Wi-Fi "
                    + "recommended) inside the game screen and prepares "
                    + "them once. After that, PLAY opens the game directly. "
                    + "Offline profile \"Player\" is ready; Microsoft "
                    + "sign-in is optional, only for most servers.");
        }
        // No overlay permission check: PLAY never blocks on it.
        mPreparing = true;
        mPlayButton.setEnabled(false);
        mProgress.setVisibility(ProgressBar.VISIBLE);
        new Thread(() -> {
            try {
                RustEngineManager.ensureEngine(this, (message, percent) ->
                        runOnUiThread(() -> {
                            mStatus.setText(message);
                            mProgress.setProgress(percent);
                        }));
                runOnUiThread(this::launchRustGame);
            } catch (Exception e) {
                runOnUiThread(() -> {
                    mPreparing = false;
                    mPlayButton.setEnabled(true);
                    mProgress.setVisibility(ProgressBar.GONE);
                    mStatus.setText("Could not prepare the Rust engine: " + e.getMessage());
                });
            }
        }, "axero-rust-prepare").start();
    }

    private static String apiLabel(String api) {
        if (RustGraphicsConfig.API_OPENGL.equals(api)) return "OpenGL ES 3.2";
        if (RustGraphicsConfig.API_VULKAN.equals(api)) return "Vulkan";
        return "Auto";
    }

    private void launchRustGame() {
        // Engine providers are disabled in the manifest so they never
        // instantiate at launcher startup; enable them only now.
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            for (String provider : new String[]{
                    "io.github.juanluci.starling.UpdateProvider",
                    "io.github.juanluci.starling.GameFolderProvider"}) {
                pm.setComponentEnabledSetting(new ComponentName(this, provider),
                        android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        android.content.pm.PackageManager.DONT_KILL_APP);
            }
        } catch (Exception ignored) {}
        mPreparing = false;
        mPlayButton.setEnabled(true);
        mProgress.setVisibility(ProgressBar.GONE);
        Intent game = new Intent();
        game.setComponent(new ComponentName(this, RustEngineManager.GAME_ACTIVITY));
        game.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        RustDirectLaunch.addExtras(this, game);
        try {
            startActivity(game);
        } catch (Exception e) {
            mStatus.setText("Could not open the Rust game: " + e.getMessage());
        }
    }
}
