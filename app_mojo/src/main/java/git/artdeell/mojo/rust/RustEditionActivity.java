package git.artdeell.mojo.rust;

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

import com.ashmeet.hyperlauncher.android.HyperActivity;

/**
 * Rust Mode play + settings.
 *
 * PLAY (EXTRA_AUTOPLAY) prepares the engine home, offline account and
 * graphics choice, then launches the game directly — no settings
 * screen, no second launcher, no setup screen, and no overlay /
 * display-over-other-apps permission is ever requested.
 *
 * The direct-launch host follows Hyper Launcher v3 (LGPL-3.0,
 * https://github.com/ashmeet-op/Hyper_Launcher_v3); the engine is
 * Horizon (Minecraft: Java Edition 26.3 rewritten in Rust), bundled
 * inside AxeroLauncher as native libraries. On the first start the
 * engine downloads and prepares the Minecraft game files itself
 * (~2 GB free space, once).
 */
public class RustEditionActivity extends FragmentActivity {
    public static final String EXTRA_AUTOPLAY = "axero_rust_autoplay";

    /** Intent that prepares and plays right away. */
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
        title.setText(autoplay ? "Rust Mode — starting game…"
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

        Button shareLog = new Button(this);
        shareLog.setText("SHARE RUST LOG");
        shareLog.setOnClickListener(v -> shareRustLog());
        root.addView(shareLog);

        setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        updateStatus();
        if (autoplay) prepareAndPlay();
    }

    private static boolean engineAbiSupported() {
        for (String abi : Build.SUPPORTED_ABIS) {
            if ("armeabi-v7a".equals(abi)) return true;
        }
        return false;
    }

    private void updateStatus() {
        String state = engineAbiSupported()
                ? "bundled in this APK (32-bit), PLAY opens the game directly"
                : "this build has no Rust engine for this CPU (32-bit ARM only)";
        mStatus.setText("Engine: Horizon Rust Edition 26.3 — " + state
                + "\nGraphics API: " + apiLabel(AxeroMode.rustGraphicsApi(this))
                + " (OpenGL ES " + RustGraphicsConfig.glEsVersion(this)
                + ", Vulkan " + (RustGraphicsConfig.hasVulkan(this) ? "yes" : "no") + ")"
                + "\nFirst start only: the engine downloads the Minecraft "
                + "game files (~2 GB free space, Wi-Fi recommended) and "
                + "prepares them once.");
    }

    private void prepareAndPlay() {
        if (mPreparing) return;
        if (!engineAbiSupported()) {
            String message = "Rust Mode needs a 32-bit ARM (armeabi-v7a) "
                    + "engine build, which this APK does not include for "
                    + "this phone. Java Mode still works.";
            mStatus.setText(message);
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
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
        // PowerVR) and pre-create profile + offline account so PLAY
        // goes straight to the game. No overlay permission check:
        // PLAY never blocks on it.
        mPreparing = true;
        mPlayButton.setEnabled(false);
        mProgress.setIndeterminate(true);
        mProgress.setVisibility(ProgressBar.VISIBLE);
        mStatus.setText("Preparing Java 25 for the Rust engine "
                + "(one-time download, about 27 MB, Wi-Fi recommended). "
                + "Axero installs it in the engine's own folder so the "
                + "game never shows its stuck Java download…");
        new Thread(() -> {
            String error = null;
            try {
                // The engine preparer ignores JAVA_HOME and always
                // downloads its own Java into preparer/jre25 unless
                // the pinned runtime + marker are already there.
                // Install exactly that, with progress, first.
                RustJavaPreparer.ensureInstalled(this,
                        (message, percent) -> runOnUiThread(() -> {
                            mProgress.setIndeterminate(false);
                            mProgress.setProgress(percent);
                            mStatus.setText(message);
                        }));
                String diag = RustDiagnostics.checkAndLog(this);
                runOnUiThread(() -> mStatus.setText(
                        "Rust check: " + diag + "\nStarting game…"));
                RustGraphicsConfig.apply(this, api);
                RustDirectLaunch.prepareProfile(this);
            } catch (Exception e) {
                error = e.getMessage();
            }
            String failure = error;
            runOnUiThread(() -> {
                mPreparing = false;
                mPlayButton.setEnabled(true);
                mProgress.setVisibility(ProgressBar.GONE);
                if (failure != null) {
                    mStatus.setText("Could not prepare Java for Rust: "
                            + failure + "\nCheck your internet "
                            + "connection and tap PLAY again. Your "
                            + "downloaded game files are kept.");
                    return;
                }
                if (!RustDirectLaunch.isGamePrepared(this)) {
                    mStatus.setText("Java is ready. First Rust start "
                            + "only: the engine downloads the Minecraft "
                            + "26.3 game files (~2 GB free, Wi-Fi "
                            + "recommended) inside the game screen and "
                            + "prepares them once. After that, PLAY "
                            + "opens the game directly.");
                }
                launchRustGame();
            });
        }, "axero-rust-prepare").start();
    }

    private static String apiLabel(String api) {
        if (RustGraphicsConfig.API_OPENGL.equals(api)) return "OpenGL ES 3.2";
        if (RustGraphicsConfig.API_VULKAN.equals(api)) return "Vulkan";
        return "Auto";
    }

    private void shareRustLog() {
        new Thread(() -> {
            try {
                RustDiagnostics.checkAndLog(this);
            } catch (Throwable ignored) {}
            runOnUiThread(() -> {
                java.io.File log = RustDiagnostics.logFile(this);
                String text = "";
                try {
                    byte[] data = java.nio.file.Files.readAllBytes(log.toPath());
                    text = new String(data, java.nio.charset.StandardCharsets.UTF_8);
                } catch (Throwable ignored) {}
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_SUBJECT, "Axero Rust log");
                share.putExtra(Intent.EXTRA_TEXT,
                        text.isEmpty() ? "No Rust log yet. Tap PLAY first." : text);
                startActivity(Intent.createChooser(share, "Share Rust log"));
            });
        }, "axero-rust-log").start();
    }

    private void launchRustGame() {
        Intent game = new Intent(this, HyperActivity.class);
        game.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        RustDirectLaunch.addExtras(this, game);
        startActivity(game);
    }
}
