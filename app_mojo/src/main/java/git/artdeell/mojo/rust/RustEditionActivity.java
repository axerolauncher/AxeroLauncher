package git.artdeell.mojo.rust;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import git.artdeell.mojo.CustomControlsActivity;
import git.artdeell.mojo.Tools;

/**
 * Rust Mode settings + play, in MojoLauncher style.
 *
 * The Rust engine (Starling, Android port of Horizon: Minecraft: Java
 * Edition 26.3 rewritten in Rust) is embedded in AxeroLauncher and runs
 * in Axero's own process - no separate app is installed or opened.
 * Rust settings here are stored separately from Java Mode (Mojo) settings.
 * Custom controls are MojoLauncher layouts (controlmap/*.json, importable
 * from MojoLauncher), drawn over the Rust game by RustControlsOverlayService.
 *
 * Required Notice: Copyright The Starling contributors
 * (https://github.com/starling-client/starling)
 */
public class RustEditionActivity extends Activity {
    private TextView mStatus;
    private ProgressBar mProgress;
    private Button mPlayButton;
    private volatile boolean mPreparing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AxeroMode.setMode(this, AxeroMode.MODE_RUST);
        SharedPreferences prefs = AxeroMode.prefs(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0A1F16); // Emerald Night dark green, white text readable
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setTextColor(0xFFFFFFFF);
        title.setShadowLayer(3f, 0f, 1f, 0xAA000000);
        title.setText("Rust Mode — Minecraft 26.3");
        title.setTextSize(20);
        root.addView(title);

        TextView about = new TextView(this);
        about.setTextColor(0xFFB7E4C7);
        about.setText("Ang Rust engine ay nasa loob mismo ng AxeroLauncher — walang ibang "
                + "app na i-install o bubuksan. Based on Starling "
                + "(github.com/starling-client/starling), free and open source. "
                + "Kailangan mo ng sarili mong Microsoft account na may Minecraft: "
                + "Java Edition; walang Mojang files na kasama.");
        root.addView(about);

        final TextView renderLabel = new TextView(this);
        renderLabel.setTextColor(0xFFFFFFFF);
        int render = AxeroMode.rustRenderDistance(this);
        renderLabel.setText("Render distance: " + render + " chunks");
        root.addView(renderLabel);
        SeekBar renderBar = new SeekBar(this);
        renderBar.setMax(12);
        renderBar.setProgress(Math.max(2, Math.min(12, render)));
        renderBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                int chunks = Math.max(2, value);
                renderLabel.setText("Render distance: " + chunks + " chunks");
                prefs.edit().putInt(AxeroMode.KEY_RUST_RENDER_DISTANCE, chunks).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        root.addView(renderBar);

        root.addView(label("Graphics"));
        Spinner graphics = spinner(new String[]{"fast", "fancy"}, AxeroMode.rustGraphics(this));
        graphics.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putString(AxeroMode.KEY_RUST_GRAPHICS, value).apply();
            }
        });
        root.addView(graphics);

        root.addView(label("Performance"));
        Spinner performance = spinner(new String[]{"battery", "balanced", "performance"},
                AxeroMode.rustPerformance(this));
        performance.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putString(AxeroMode.KEY_RUST_PERFORMANCE, value).apply();
            }
        });
        root.addView(performance);

        root.addView(label("Custom controls (MojoLauncher layout)"));
        Spinner controls = spinner(controlLayouts(), AxeroMode.rustControlsLayout(this));
        controls.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putString(AxeroMode.KEY_RUST_CONTROLS_LAYOUT, value).apply();
            }
        });
        root.addView(controls);

        CheckBox overlay = new CheckBox(this);
        overlay.setTextColor(0xFFFFFFFF);
        overlay.setText("Ipakita ang Mojo controls sa ibabaw ng Rust game");
        overlay.setChecked(AxeroMode.rustControlsOverlay(this));
        overlay.setOnCheckedChangeListener((view, checked) ->
                prefs.edit().putBoolean(AxeroMode.KEY_RUST_CONTROLS_OVERLAY, checked).apply());
        root.addView(overlay);

        Button editControls = new Button(this);
        editControls.setText("Edit / import custom controls (Mojo)");
        editControls.setOnClickListener(v ->
                startActivity(new Intent(this, CustomControlsActivity.class)));
        root.addView(editControls);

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

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        updateStatus();
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setTextColor(0xFFFFFFFF);
        view.setText(text);
        return view;
    }

    private Spinner spinner(String[] values, String selected) {
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, values));
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(selected)) spinner.setSelection(i);
        }
        return spinner;
    }

    private abstract static class SimpleItemSelected
            implements android.widget.AdapterView.OnItemSelectedListener {
        abstract void onSelected(String value);
        @Override
        public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view,
                                   int position, long id) {
            onSelected(String.valueOf(parent.getItemAtPosition(position)));
        }
        @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
    }

    private String[] controlLayouts() {
        List<String> names = new ArrayList<>();
        names.add("default");
        try {
            File dir = new File(Tools.CTRLMAP_PATH);
            File[] files = dir.listFiles((d, name) -> name.endsWith(".json"));
            if (files != null) {
                for (File file : files) {
                    String name = file.getName().replace(".json", "");
                    if (!names.contains(name)) names.add(name);
                }
            }
        } catch (Exception ignored) {}
        return names.toArray(new String[0]);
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
                + "\nKailangan: Android 8+ (9+ para sa embedded launch) at Vulkan GPU. "
                + "Unang bukas, maghahanda ang game ng files (~2 GB free space, Wi-Fi).");
    }

    private void prepareAndPlay() {
        if (mPreparing) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Toast.makeText(this, "Rust Mode needs Android 9+ for the embedded engine",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (AxeroMode.rustControlsOverlay(this) && !RustControlsOverlayService.canDraw(this)) {
            Toast.makeText(this, "Payagan ang overlay para sa Mojo controls, tapos PLAY ulit",
                    Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
            return;
        }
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
                    mStatus.setText("Hindi naihanda ang Rust engine: " + e.getMessage());
                });
            }
        }, "axero-rust-prepare").start();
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
        if (AxeroMode.rustControlsOverlay(this)) {
            try {
                startService(new Intent(this, RustControlsOverlayService.class));
            } catch (Exception ignored) {}
        }
        Intent game = new Intent();
        game.setComponent(new ComponentName(this, RustEngineManager.GAME_ACTIVITY));
        game.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(game);
        } catch (Exception e) {
            mStatus.setText("Hindi nabuksan ang Rust game: " + e.getMessage());
        }
    }
}
