package git.artdeell.mojo.rust;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Rust Edition 26.3 entry point.
 *
 * The engine is Starling, the Android port of Horizon (Minecraft: Java Edition
 * 26.3 rewritten in Rust). AxeroLauncher does not bundle or modify the engine:
 * it downloads the pinned, unmodified APK from the official Starling GitHub
 * release, verifies its SHA-256, hands it to Android's installer, and can
 * launch the installed app. No Mojang files are included; the user signs in
 * inside Starling with their own Microsoft account that owns Java Edition.
 */
public class RustEditionActivity extends Activity {
    private static final String STARLING_PACKAGE = "io.github.juanluci.starling";
    private static final String STARLING_VERSION = "0.9.3";
    private static final String RELEASES_URL = "https://github.com/starling-client/starling/releases/tag/v0.9.3";

    private TextView mStatus;
    private ProgressBar mProgress;
    private Button mDownloadButton;
    private Button mOpenButton;
    private volatile boolean mDownloading;

    private static class EngineBuild {
        final String abi;
        final String fileName;
        final long sizeBytes;
        final String sha256;
        EngineBuild(String abi, long sizeBytes, String sha256) {
            this.abi = abi;
            this.fileName = "starling-" + STARLING_VERSION + "-" + abi + ".apk";
            this.sizeBytes = sizeBytes;
            this.sha256 = sha256;
        }
        String url() {
            return "https://github.com/starling-client/starling/releases/download/v"
                    + STARLING_VERSION + "/" + fileName;
        }
    }

    // Pinned official Starling v0.9.3 release assets (GitHub release digests, 2026-12-17).
    private static EngineBuild pickBuild() {
        for (String abi : Build.SUPPORTED_ABIS) {
            switch (abi) {
                case "arm64-v8a":
                    return new EngineBuild(abi, 95218417L,
                            "e0c75d72345c82e03b412dd7cb60d5faee79915ddc4b6b6e08260ec544df6cb8");
                case "armeabi-v7a":
                    return new EngineBuild(abi, 55867308L,
                            "45e5f3be5c1b44854056e193f34caab0af9210ddea644e2e49a122c084afcfc8");
                case "x86_64":
                    return new EngineBuild(abi, 66770840L,
                            "0838cbb7bebfa9ac2ea23cf5480c2e3b083958526297773cf0ff34e88cba85d2");
                case "x86":
                    return new EngineBuild(abi, 72185740L,
                            "f8414189736a3d11454f6d8ff1af592daf474cc793d3eccbdab0068bf74a9cdd");
                default:
                    break;
            }
        }
        return null;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Minecraft Rust Edition 26.3");
        title.setTextSize(22);
        root.addView(title);

        TextView info = new TextView(this);
        info.setText("Engine: Starling v" + STARLING_VERSION
                + ", the Android port of Horizon (Java Edition 26.3 rewritten in Rust, no JVM).\n\n"
                + "AxeroLauncher downloads the unmodified engine APK from the official "
                + "starling-client/starling GitHub release and checks its SHA-256 before "
                + "Android installs it. Nothing is bundled in AxeroLauncher.\n\n"
                + "You need your own Microsoft account that owns Minecraft: Java Edition. "
                + "Starling fetches and prepares the game files from Mojang on first start "
                + "(about 2 GB free space; slower phones take longer).\n\n"
                + "Low-end note: a 32-bit (armeabi-v7a) build exists, but Starling needs "
                + "Android 8+ and a Vulkan-capable GPU driver. Very old phones without "
                + "Vulkan cannot run it, even if the APK installs.");
        root.addView(info);

        mStatus = new TextView(this);
        mStatus.setPadding(0, pad, 0, pad);
        root.addView(mStatus);

        mProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        mProgress.setMax(100);
        mProgress.setVisibility(ProgressBar.GONE);
        root.addView(mProgress);

        mDownloadButton = new Button(this);
        mDownloadButton.setOnClickListener(v -> startDownload());
        root.addView(mDownloadButton);

        mOpenButton = new Button(this);
        mOpenButton.setText("Open Rust Edition");
        mOpenButton.setOnClickListener(v -> openEngine());
        root.addView(mOpenButton);

        Button releasesButton = new Button(this);
        releasesButton.setText("Official Starling releases (credits & license)");
        releasesButton.setOnClickListener(v ->
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL))));
        root.addView(releasesButton);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        refreshState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
    }

    private String installedVersion() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(STARLING_PACKAGE, 0);
            return info.versionName != null ? info.versionName : "?";
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private void refreshState() {
        if (mStatus == null || mDownloading) return;
        EngineBuild build = pickBuild();
        String installed = installedVersion();
        if (build == null) {
            mStatus.setText("No Starling build for this CPU (" + Build.SUPPORTED_ABIS[0] + ").");
            mDownloadButton.setEnabled(false);
        } else {
            mStatus.setText("This phone: " + build.abi + " · engine download "
                    + String.format(Locale.US, "%.1f MB", build.sizeBytes / 1048576.0)
                    + (installed != null
                            ? "\nInstalled: Starling " + installed
                            : "\nNot installed yet."));
            mDownloadButton.setEnabled(true);
            mDownloadButton.setText(installed != null
                    ? "Re-download / update engine v" + STARLING_VERSION
                    : "Download & install engine v" + STARLING_VERSION);
        }
        mOpenButton.setEnabled(installed != null);
    }

    private void openEngine() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(STARLING_PACKAGE);
        if (intent == null) {
            Toast.makeText(this, "Rust Edition is not installed yet.", Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(intent);
    }

    private void startDownload() {
        final EngineBuild build = pickBuild();
        if (build == null || mDownloading) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this,
                    "Allow AxeroLauncher to install apps, then tap download again.",
                    Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        mDownloading = true;
        mDownloadButton.setEnabled(false);
        mProgress.setVisibility(ProgressBar.VISIBLE);
        mProgress.setProgress(0);
        new Thread(() -> {
            try {
                File dir = new File(getCacheDir(), "rust-edition");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cannot create cache folder");
                File apk = new File(dir, build.fileName);
                download(build, apk);
                String actual = sha256(apk);
                if (!build.sha256.equalsIgnoreCase(actual)) {
                    //noinspection ResultOfMethodCallIgnored
                    apk.delete();
                    throw new Exception("SHA-256 mismatch, download discarded.");
                }
                runOnUiThread(() -> {
                    mDownloading = false;
                    mProgress.setVisibility(ProgressBar.GONE);
                    mStatus.setText("Download verified. Opening Android installer…");
                    install(apk);
                    refreshState();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    mDownloading = false;
                    mProgress.setVisibility(ProgressBar.GONE);
                    mStatus.setText("Download failed: " + e.getMessage()
                            + "\nCheck your connection and try again, or use the official releases page.");
                    refreshState();
                });
            }
        }, "axero-rust-download").start();
    }

    private void download(EngineBuild build, File dest) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(build.url()).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(60000);
        conn.setRequestProperty("User-Agent", "AxeroLauncher");
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + " from GitHub");
        long total = conn.getContentLengthLong();
        if (total <= 0) total = build.sizeBytes;
        long done = 0;
        byte[] buf = new byte[65536];
        try (InputStream in = conn.getInputStream();
             FileOutputStream out = new FileOutputStream(dest)) {
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                final int pct = (int) Math.min(100, done * 100 / total);
                final long doneNow = done;
                runOnUiThread(() -> {
                    mProgress.setProgress(pct);
                    mStatus.setText(String.format(Locale.US,
                            "Downloading Starling v%s (%s)… %d%% (%.1f / %.1f MB)",
                            STARLING_VERSION, build.abi, pct,
                            doneNow / 1048576.0, build.sizeBytes / 1048576.0));
                });
            }
        } finally {
            conn.disconnect();
        }
        if (dest.length() != build.sizeBytes) {
            throw new Exception("Incomplete download (" + dest.length() + " bytes).");
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[65536];
        try (InputStream in = new FileInputStream(file)) {
            int n;
            while ((n = in.read(buf)) > 0) digest.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : digest.digest()) sb.append(String.format(Locale.US, "%02x", b));
        return sb.toString();
    }

    private void install(File apk) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
    }
}
