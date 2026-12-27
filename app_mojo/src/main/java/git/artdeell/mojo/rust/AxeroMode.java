package git.artdeell.mojo.rust;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * AxeroLauncher mode + per-mode settings.
 *
 * Java Mode uses MojoLauncher's original settings (LauncherPreferences,
 * instances/profiles) untouched. Rust Mode keeps its own settings here so
 * switching modes never overwrites the other mode's values. The custom
 * control layout choice is a MojoLauncher controlmap layout name, shared
 * format for both modes.
 */
public final class AxeroMode {
    public static final String MODE_JAVA = "java";
    public static final String MODE_RUST = "rust";

    private static final String PREFS = "axero_mode_settings";
    private static final String KEY_MODE = "mode";

    // Rust Mode settings (separate from Java Mode / Mojo settings).
    public static final String KEY_RUST_RENDER_DISTANCE = "rust_render_distance";
    public static final String KEY_RUST_GRAPHICS = "rust_graphics"; // fast|fancy
    public static final String KEY_RUST_GRAPHICS_API = "rust_graphics_api"; // auto|opengl|vulkan
    public static final String KEY_RUST_PERFORMANCE = "rust_performance"; // battery|balanced|performance
    public static final String KEY_RUST_CONTROLS_LAYOUT = "rust_controls_layout";

    private AxeroMode() {}

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String mode(Context context) {
        return prefs(context).getString(KEY_MODE, MODE_JAVA);
    }

    public static boolean isRust(Context context) {
        return MODE_RUST.equals(mode(context));
    }

    public static void setMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_MODE, mode).apply();
    }

    public static int rustRenderDistance(Context context) {
        return prefs(context).getInt(KEY_RUST_RENDER_DISTANCE, 4);
    }

    public static String rustGraphics(Context context) {
        return prefs(context).getString(KEY_RUST_GRAPHICS, "fast");
    }

    /**
     * Rust graphics API. Default OpenGL ES: PowerVR GE8320 (Redmi A2+)
     * supports OpenGL ES 3.2, while its Vulkan driver black-screens in
     * this engine. Vulkan/Auto remain selectable in Rust Settings.
     */
    public static String rustGraphicsApi(Context context) {
        return prefs(context).getString(KEY_RUST_GRAPHICS_API,
                RustGraphicsConfig.API_OPENGL);
    }

    public static String rustPerformance(Context context) {
        return prefs(context).getString(KEY_RUST_PERFORMANCE, "balanced");
    }

    public static String rustControlsLayout(Context context) {
        return prefs(context).getString(KEY_RUST_CONTROLS_LAYOUT, "default");
    }
}
