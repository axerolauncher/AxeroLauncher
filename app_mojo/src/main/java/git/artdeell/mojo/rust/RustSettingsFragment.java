package git.artdeell.mojo.rust;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import git.artdeell.mojo.CustomControlsActivity;
import git.artdeell.mojo.R;
import git.artdeell.mojo.axero.HotspotMultiplayerActivity;
import git.artdeell.mojo.axero.TikTokLiveActivity;
import git.artdeell.mojo.Tools;

/**
 * Rust Mode settings, shown beside Mojo (Java) settings in the settings
 * screen. Stored separately from Java Mode settings. No overlay /
 * display-over-other-apps is used anywhere: Rust uses the engine's own
 * in-game touch controls, and the Mojo control layout can be selected,
 * edited and imported here.
 */
public class RustSettingsFragment extends Fragment {
    public static final String TAG = "RustSettingsFragment";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        SharedPreferences prefs = AxeroMode.prefs(requireContext());
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(0, 0, 0, pad);

        TextView title = text("Rust Mode — Minecraft 26.3", 20, true);
        root.addView(title);
        TextView about = new TextView(requireContext());
        about.setTextColor(0xFFB7E4C7);
        about.setText("The Rust engine runs inside AxeroLauncher itself — no other app "
                + "to install or open, and no display-over-other-apps permission. "
                + "Direct launch follows Hyper Launcher v3 "
                + "(github.com/ashmeet-op/Hyper_Launcher_v3, LGPL-3.0); the engine "
                + "is Horizon, Minecraft: Java Edition 26.3 rewritten in Rust. "
                + "First start downloads the game files once (~2 GB free). "
                + "No Mojang files are included.");
        root.addView(about);

        final TextView renderLabel = text("", 16, false);
        int render = AxeroMode.rustRenderDistance(requireContext());
        renderLabel.setText("Render distance: " + render + " chunks");
        root.addView(renderLabel);
        SeekBar renderBar = new SeekBar(requireContext());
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

        root.addView(text("Graphics API", 16, false));
        final String[] apiValues = {RustGraphicsConfig.API_OPENGL,
                RustGraphicsConfig.API_VULKAN, RustGraphicsConfig.API_AUTO};
        final String[] apiLabels = {"OpenGL ES 3.2 (recommended for PowerVR / low-end)",
                "Vulkan", "Auto"};
        Spinner api = new Spinner(requireContext());
        api.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, apiLabels));
        String currentApi = AxeroMode.rustGraphicsApi(requireContext());
        for (int i = 0; i < apiValues.length; i++) {
            if (apiValues[i].equals(currentApi)) api.setSelection(i);
        }
        api.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                prefs.edit().putString(AxeroMode.KEY_RUST_GRAPHICS_API,
                        apiValues[position]).apply();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        root.addView(api);
        TextView apiNote = new TextView(requireContext());
        apiNote.setTextColor(0xFFB7E4C7);
        apiNote.setText("This phone's GPU (PowerVR GE8320) supports OpenGL ES 3.2. "
                + "Its Vulkan driver can show a black screen in Rust Mode, so "
                + "OpenGL ES 3.2 is the default. Java Mode also has an "
                + "OpenGL 3.2 renderer (LTW) in Java Settings.");
        root.addView(apiNote);

        root.addView(text("Graphics", 16, false));
        Spinner graphics = spinner(new String[]{"fast", "fancy"},
                AxeroMode.rustGraphics(requireContext()));
        graphics.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putString(AxeroMode.KEY_RUST_GRAPHICS, value).apply();
            }
        });
        root.addView(graphics);

        root.addView(text("Performance", 16, false));
        Spinner performance = spinner(new String[]{"battery", "balanced", "performance"},
                AxeroMode.rustPerformance(requireContext()));
        performance.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putString(AxeroMode.KEY_RUST_PERFORMANCE, value).apply();
            }
        });
        root.addView(performance);

        root.addView(text("Custom controls (MojoLauncher layout)", 16, false));
        Spinner controls = spinner(controlLayouts(),
                AxeroMode.rustControlsLayout(requireContext()));
        controls.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putString(AxeroMode.KEY_RUST_CONTROLS_LAYOUT, value).apply();
            }
        });
        root.addView(controls);

        TextView controlsNote = new TextView(requireContext());
        controlsNote.setTextColor(0xFFB7E4C7);
        controlsNote.setText("Rust uses its own in-game touch controls. No overlay "
                + "permission is needed. You can edit or import your MojoLauncher "
                + "control layout here.");
        root.addView(controlsNote);

        Button editControls = new Button(requireContext());
        editControls.setText("Edit / import custom controls (Mojo)");
        editControls.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        root.addView(editControls);


        root.addView(text("Particles", 16, false));
        Spinner particles = spinner(new String[]{"Off", "On"},
                prefs.getBoolean("rust_particles", false) ? "On" : "Off");
        particles.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putBoolean("rust_particles", "On".equals(value)).apply();
            }
        });
        root.addView(particles);

        root.addView(text("Performance preset", 16, false));
        Spinner preset = spinner(new String[]{"Low-End", "Balanced", "Smooth"},
                prefs.getString("preset", "Low-End"));
        preset.setOnItemSelectedListener(new SimpleItemSelected() {
            @Override void onSelected(String value) {
                prefs.edit().putString("preset", value).apply();
            }
        });
        root.addView(preset);

        Button hotspot = new Button(requireContext());
        hotspot.setText("Hotspot Multiplayer");
        hotspot.setAllCaps(false);
        hotspot.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), HotspotMultiplayerActivity.class)));
        root.addView(hotspot);

        Button tiktok = new Button(requireContext());
        tiktok.setText("TikTok LIVE");
        tiktok.setAllCaps(false);
        tiktok.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), TikTokLiveActivity.class)));
        root.addView(tiktok);

        // Card rows: wrap every label + control pair in a rounded card.
        java.util.List<View> children = new java.util.ArrayList<>();
        for (int i = 0; i < root.getChildCount(); i++) children.add(root.getChildAt(i));
        root.removeAllViews();
        LinearLayout card = null;
        for (View child : children) {
            if (child instanceof TextView && ((TextView) child).getTextSize() > 17
                    * getResources().getDisplayMetrics().scaledDensity) {
                root.addView(child);
                card = null;
                continue;
            }
            if (card == null || child instanceof Button) {
                card = new LinearLayout(requireContext());
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundResource(R.drawable.axero_card);
                int cp = (int) (14 * getResources().getDisplayMetrics().density);
                card.setPadding(cp, cp, cp, cp);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = (int) (10 * getResources().getDisplayMetrics().density);
                root.addView(card, lp);
            }
            card.addView(child);
            if (child instanceof Button) card = null;
        }

        ScrollView scroll = new ScrollView(requireContext());
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private TextView text(String value, int sizeSp, boolean bold) {
        TextView view = new TextView(requireContext());
        view.setTextColor(0xFFFFFFFF);
        view.setShadowLayer(3f, 0f, 1f, 0xAA000000);
        view.setText(value);
        view.setTextSize(sizeSp);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return view;
    }

    private Spinner spinner(String[] values, String selected) {
        Spinner spinner = new Spinner(requireContext());
        spinner.setAdapter(new ArrayAdapter<>(requireContext(),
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
        public void onItemSelected(android.widget.AdapterView<?> parent, View view,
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
}
