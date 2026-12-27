package git.artdeell.mojo.axero;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import git.artdeell.mojo.CustomControlsActivity;
import git.artdeell.mojo.LauncherActivity;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.rust.AxeroMode;
import git.artdeell.mojo.rust.RustEditionActivity;

/**
 * AxeroLauncher landscape home: sidebar navigation, Java/Rust mode switch,
 * glass-style cards (translucent rounded panels, no blur/animations so it
 * stays light on low-end phones), big PLAY, FPS/RAM indicator, presets.
 *
 * Java Mode PLAY/settings open MojoLauncher's original flow; Rust Mode
 * PLAY/settings open the embedded Rust engine screens. Settings differ
 * per mode and are stored separately.
 */
public class AxeroHomeActivity extends Activity {
    private static final int BG = 0xFF0B241A;
    private static final int CARD = 0xCC143527;
    private static final int ACCENT = 0xFF3E9B6E;
    private static final int ACCENT_LIGHT = 0xFF57C98B;
    private static final int TEXT = 0xFFF2F7F3;
    private static final int MUTED = 0xFFA9CBB6;

    private LinearLayout mContent;
    private TextView mFpsRam;
    private Button mJavaMode;
    private Button mRustMode;
    private String mPanel = "Home";
    private int mFrames;
    private long mFpsStart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(BG);
        root.addView(sidebar(), new LinearLayout.LayoutParams(dp(190), -1));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(14), dp(12), dp(14), dp(12));
        right.addView(modeSwitch());
        ScrollView scroll = new ScrollView(this);
        mContent = new LinearLayout(this);
        mContent.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(mContent);
        right.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(right, new LinearLayout.LayoutParams(0, -1, 1));
        setContentView(root);
        showHome();
        startFpsMeter();
        checkForUpdate(false);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable card(int fill, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), 0x553E9B6E);
        return drawable;
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private Button navButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(TEXT);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setPadding(dp(16), 0, dp(8), 0);
        button.setBackground(card(label.equals(mPanel) ? ACCENT : 0x00000000, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.setMargins(dp(10), dp(3), dp(10), dp(3));
        button.setLayoutParams(lp);
        return button;
    }

    private View sidebar() {
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setBackground(card(CARD, 22));
        side.setPadding(dp(6), dp(16), dp(6), dp(12));
        TextView logo = text("AXERO", 30, TEXT, true);
        logo.setPadding(dp(16), 0, 0, 0);
        side.addView(logo);
        TextView sub = text("LAUNCHER", 13, ACCENT_LIGHT, true);
        sub.setPadding(dp(16), 0, 0, dp(14));
        side.addView(sub);

        String[] items = {"Home", "Controls", "Hotspot", "TikTok LIVE", "Backup", "Settings"};
        for (String item : items) {
            Button button = navButton(item);
            button.setOnClickListener(v -> onNav(item));
            side.addView(button);
        }
        View spacer = new View(this);
        side.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView name = text("Stephen", 16, TEXT, true);
        name.setPadding(dp(16), 0, 0, 0);
        side.addView(name);
        mFpsRam = text("FPS -- • RAM --", 12, MUTED, false);
        mFpsRam.setPadding(dp(16), 0, 0, dp(4));
        side.addView(mFpsRam);
        return side;
    }

    private void onNav(String item) {
        mPanel = item;
        switch (item) {
            case "Controls":
                startActivity(new Intent(this, CustomControlsActivity.class));
                break;
            case "Hotspot":
                startActivity(new Intent(this, HotspotMultiplayerActivity.class));
                break;
            case "TikTok LIVE":
                startActivity(new Intent(this, TikTokLiveActivity.class));
                break;
            case "Backup":
                backupWorlds();
                break;
            case "Settings":
                showSettings();
                break;
            default:
                showHome();
        }
        recreateSidebarSelection();
    }

    private void recreateSidebarSelection() {
        // Lightweight: rebuild only on navigation, no animations.
        LinearLayout root = (LinearLayout) ((View) mContent.getParent().getParent()).getParent();
        root.removeViewAt(0);
        root.addView(sidebar(), 0, new LinearLayout.LayoutParams(dp(190), -1));
    }

    private View modeSwitch() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(card(CARD, 28));
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        mJavaMode = modeButton("☕ JAVA MODE", AxeroMode.MODE_JAVA);
        mRustMode = modeButton("⚡ RUST MODE", AxeroMode.MODE_RUST);
        row.addView(mJavaMode, new LinearLayout.LayoutParams(0, dp(52), 1));
        row.addView(mRustMode, new LinearLayout.LayoutParams(0, dp(52), 1));

        TextView preset = text("  Low-End ON\n  Preset: " + presetName(), 14, TEXT, true);
        preset.setBackground(card(CARD, 20));
        preset.setPadding(dp(14), dp(6), dp(14), dp(6));
        preset.setOnClickListener(v -> cyclePreset());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(190), dp(64));
        lp.setMargins(dp(12), 0, 0, 0);
        row.addView(preset, lp);
        refreshModeButtons();
        return row;
    }

    private Button modeButton(String label, String mode) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(TEXT);
        button.setTextSize(17);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setAllCaps(false);
        button.setOnClickListener(v -> {
            AxeroMode.setMode(this, mode);
            refreshModeButtons();
            if ("Settings".equals(mPanel)) showSettings(); else showHome();
        });
        return button;
    }

    private void refreshModeButtons() {
        boolean rust = AxeroMode.isRust(this);
        mJavaMode.setBackground(card(rust ? 0x00000000 : ACCENT, 24));
        mRustMode.setBackground(card(rust ? ACCENT : 0x00000000, 24));
    }

    private void showHome() {
        mPanel = "Home";
        mContent.removeAllViews();
        boolean rust = AxeroMode.isRust(this);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(card(CARD, 22));
        hero.setPadding(dp(24), dp(18), dp(24), dp(18));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.setMargins(0, dp(12), 0, dp(10));
        hero.setLayoutParams(heroLp);
        hero.addView(text("Minecraft 26.3", 36, TEXT, true));
        hero.addView(text(rust ? "Rust Edition — engine sa loob ng Axero"
                : "Java Edition — Mojo engine", 16, MUTED, false));
        mContent.addView(hero);

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = rust
                ? new String[]{"Render " + AxeroMode.rustRenderDistance(this),
                        cap(AxeroMode.rustGraphics(this)) + " graphics",
                        "Mojo Controls", "Hotspot ready"}
                : new String[]{"OpenGL ES 2", ramLabel(), "Mojo Controls", "Hotspot ready"};
        for (String label : labels) chips.addView(chip(label));
        mContent.addView(chips);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, dp(14), 0, 0);
        Button play = new Button(this);
        play.setText("▶  PLAY");
        play.setTextSize(30);
        play.setTypeface(Typeface.DEFAULT_BOLD);
        play.setTextColor(0xFF06231A);
        play.setBackground(card(ACCENT_LIGHT, 26));
        play.setOnClickListener(v -> {
            if (AxeroMode.isRust(this)) {
                startActivity(new Intent(this, RustEditionActivity.class));
            } else {
                startActivity(new Intent(this, LauncherActivity.class));
            }
        });
        bottom.addView(play, new LinearLayout.LayoutParams(0, dp(84), 1.6f));

        LinearLayout settings = new LinearLayout(this);
        settings.setOrientation(LinearLayout.VERTICAL);
        settings.setBackground(card(CARD, 22));
        settings.setPadding(dp(18), dp(12), dp(18), dp(12));
        settings.addView(text("⚙ Settings", 22, TEXT, true));
        settings.addView(text("hiwalay bawat mode", 13, MUTED, false));
        settings.setOnClickListener(v -> onNav("Settings"));
        LinearLayout.LayoutParams setLp = new LinearLayout.LayoutParams(0, dp(84), 1);
        setLp.setMargins(dp(12), 0, 0, 0);
        bottom.addView(settings, setLp);
        mContent.addView(bottom);
    }

    private TextView chip(String label) {
        TextView chip = text(label, 14, TEXT, true);
        chip.setBackground(card(CARD, 20));
        chip.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, 0, dp(10), 0);
        chip.setLayoutParams(lp);
        return chip;
    }

    private void showSettings() {
        mPanel = "Settings";
        mContent.removeAllViews();
        boolean rust = AxeroMode.isRust(this);
        TextView title = text(rust ? "Rust Settings" : "Java Settings", 28, TEXT, true);
        title.setPadding(0, dp(12), 0, dp(8));
        mContent.addView(title);

        addSettingRow("Preset", presetName(), v -> cyclePreset());
        if (rust) {
            addSettingRow("Render distance", AxeroMode.rustRenderDistance(this) + " chunks",
                    v -> startActivity(new Intent(this, RustEditionActivity.class)));
            addSettingRow("Graphics", cap(AxeroMode.rustGraphics(this)),
                    v -> startActivity(new Intent(this, RustEditionActivity.class)));
            addSettingRow("Particles", particlesOn() ? "On" : "Off", v -> {
                AxeroMode.prefs(this).edit().putBoolean("rust_particles", !particlesOn()).apply();
                showSettings();
            });
            addSettingRow("Controls", "Mojo layout: " + AxeroMode.rustControlsLayout(this),
                    v -> startActivity(new Intent(this, CustomControlsActivity.class)));
        } else {
            addSettingRow("Renderer", "OpenGL ES 2 (lightest)",
                    v -> startActivity(new Intent(this, LauncherActivity.class)));
            addSettingRow("RAM", ramLabel(),
                    v -> startActivity(new Intent(this, LauncherActivity.class)));
            addSettingRow("Controls", "Mojo layout",
                    v -> startActivity(new Intent(this, CustomControlsActivity.class)));
        }
        addSettingRow("FPS overlay", fpsOverlayOn() ? "ON" : "OFF", v -> {
            AxeroMode.prefs(this).edit().putBoolean("fps_overlay", !fpsOverlayOn()).apply();
            showSettings();
        });
        addSettingRow("Check for updates", "GitHub", v -> checkForUpdate(true));
    }

    private void addSettingRow(String label, String value, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(card(CARD, 18));
        row.setPadding(dp(20), dp(14), dp(20), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(4), 0, dp(4));
        row.setLayoutParams(lp);
        row.addView(text(label, 17, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(value, 16, ACCENT_LIGHT, true));
        row.setOnClickListener(listener);
        mContent.addView(row);
    }

    private boolean particlesOn() {
        return AxeroMode.prefs(this).getBoolean("rust_particles", false);
    }

    private boolean fpsOverlayOn() {
        return AxeroMode.prefs(this).getBoolean("fps_overlay", true);
    }

    private String presetName() {
        return AxeroMode.prefs(this).getString("preset", "Low-End");
    }

    /** One-tap presets: apply to both modes' own settings. */
    private void cyclePreset() {
        String[] presets = {"Low-End", "Balanced", "Smooth"};
        int next = 0;
        for (int i = 0; i < presets.length; i++) {
            if (presets[i].equals(presetName())) next = (i + 1) % presets.length;
        }
        applyPreset(presets[next]);
        Toast.makeText(this, "Preset: " + presets[next], Toast.LENGTH_SHORT).show();
        recreate();
    }

    private void applyPreset(String preset) {
        SharedPreferences.Editor editor = AxeroMode.prefs(this).edit();
        editor.putString("preset", preset);
        int render;
        String graphics;
        String performance;
        int ramMb;
        switch (preset) {
            case "Smooth":
                render = 8; graphics = "fancy"; performance = "performance"; ramMb = 1536;
                break;
            case "Balanced":
                render = 6; graphics = "fast"; performance = "balanced"; ramMb = 1024;
                break;
            default: // Low-End
                render = 4; graphics = "fast"; performance = "battery"; ramMb = 800;
        }
        editor.putInt(AxeroMode.KEY_RUST_RENDER_DISTANCE, render);
        editor.putString(AxeroMode.KEY_RUST_GRAPHICS, graphics);
        editor.putString(AxeroMode.KEY_RUST_PERFORMANCE, performance);
        editor.putBoolean("rust_particles", !"Low-End".equals(preset));
        editor.apply();
        try {
            LauncherPreferences.DEFAULT_PREF.edit()
                    .putInt("allocation", ramMb)
                    .putString("renderer", "opengles2")
                    .apply();
            LauncherPreferences.PREF_RAM_ALLOCATION = ramMb;
        } catch (Exception ignored) {}
    }

    private String ramLabel() {
        int ram = LauncherPreferences.PREF_RAM_ALLOCATION;
        return (ram > 0 ? ram : 800) + " MB RAM";
    }

    private static String cap(String value) {
        return value == null || value.isEmpty() ? value
                : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private void startFpsMeter() {
        mFpsStart = System.nanoTime();
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                mFrames++;
                long elapsed = frameTimeNanos - mFpsStart;
                if (elapsed >= 1_000_000_000L) {
                    int fps = (int) (mFrames * 1_000_000_000L / elapsed);
                    mFrames = 0;
                    mFpsStart = frameTimeNanos;
                    if (mFpsRam != null) {
                        mFpsRam.setText("FPS " + fps + " • RAM " + usedRamMb() + "MB");
                    }
                }
                if (!isFinishing()) Choreographer.getInstance().postFrameCallback(this);
            }
        });
    }

    private long usedRamMb() {
        ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (manager == null) return 0;
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        return (info.totalMem - info.availMem) / (1024 * 1024);
    }

    /** Zip Java + Rust world folders into Downloads/AxeroBackups. */
    private void backupWorlds() {
        Toast.makeText(this, "Nagba-backup ng worlds…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String result;
            try {
                File outDir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "AxeroBackups");
                //noinspection ResultOfMethodCallIgnored
                outDir.mkdirs();
                String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
                File zip = new File(outDir, "axero-worlds-" + stamp + ".zip");
                int count = 0;
                try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
                    File[] roots = {
                            new File(Tools.DIR_GAME_HOME),
                            new File(Environment.getExternalStorageDirectory(), "Starling"),
                            new File(getFilesDir(), "rust-engine"),
                    };
                    String[] names = {"java", "rust-starling", "rust-engine"};
                    for (int i = 0; i < roots.length; i++) {
                        count += zipWorlds(roots[i], names[i], out);
                    }
                }
                result = count > 0
                        ? "Backup saved: " + zip.getAbsolutePath() + " (" + count + " files)"
                        : "Walang world files na nakita pa";
                if (count == 0) //noinspection ResultOfMethodCallIgnored
                    zip.delete();
            } catch (Exception e) {
                result = "Backup failed: " + e.getMessage();
            }
            String message = result;
            runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
        }, "axero-backup").start();
    }

    private int zipWorlds(File root, String prefix, ZipOutputStream out) throws Exception {
        if (root == null || !root.isDirectory()) return 0;
        int count = 0;
        File[] children = root.listFiles();
        if (children == null) return 0;
        for (File child : children) {
            String name = child.getName().toLowerCase(Locale.US);
            boolean worldish = name.equals("saves") || name.equals("worlds")
                    || name.contains("world");
            if (child.isDirectory() && worldish) {
                count += zipTree(child, prefix + "/" + child.getName(), out);
            } else if (child.isDirectory()) {
                File[] inner = child.listFiles();
                if (inner != null) {
                    for (File grand : inner) {
                        String g = grand.getName().toLowerCase(Locale.US);
                        if (grand.isDirectory() && (g.equals("saves") || g.equals("worlds"))) {
                            count += zipTree(grand, prefix + "/" + child.getName() + "/" + g, out);
                        }
                    }
                }
            }
        }
        return count;
    }

    private int zipTree(File dir, String prefix, ZipOutputStream out) throws Exception {
        int count = 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        byte[] buffer = new byte[1 << 15];
        for (File file : files) {
            if (file.isDirectory()) {
                count += zipTree(file, prefix + "/" + file.getName(), out);
            } else {
                out.putNextEntry(new ZipEntry(prefix + "/" + file.getName()));
                try (FileInputStream in = new FileInputStream(file)) {
                    for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
                }
                out.closeEntry();
                count++;
            }
        }
        return count;
    }

    /** Auto-update check against the AxeroLauncher GitHub releases. */
    private void checkForUpdate(boolean manual) {
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(
                        "https://api.github.com/repos/axerolauncher/AxeroLauncher/releases/latest")
                        .openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                if (conn.getResponseCode() != 200) {
                    if (manual) runOnUiThread(() -> Toast.makeText(this,
                            "Walang release pa / hindi ma-check ang update",
                            Toast.LENGTH_LONG).show());
                    return;
                }
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }
                JSONObject json = new JSONObject(body.toString());
                String tag = json.optString("tag_name", "");
                String url = json.optString("html_url", "");
                String current = getPackageManager()
                        .getPackageInfo(getPackageName(), 0).versionName;
                boolean newer = !tag.isEmpty() && current != null && !current.contains(tag);
                if (newer || manual) {
                    runOnUiThread(() -> {
                        Toast.makeText(this, newer
                                ? "May bagong AxeroLauncher: " + tag
                                : "Updated ka na (" + tag + ")", Toast.LENGTH_LONG).show();
                        if (newer && !url.isEmpty()) {
                            try {
                                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                            } catch (Exception ignored) {}
                        }
                    });
                }
            } catch (Exception e) {
                if (manual) runOnUiThread(() -> Toast.makeText(this,
                        "Hindi ma-check ang update: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        }, "axero-update-check").start();
    }
}
