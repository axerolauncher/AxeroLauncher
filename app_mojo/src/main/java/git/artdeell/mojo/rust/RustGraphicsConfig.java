package git.artdeell.mojo.rust;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ConfigurationInfo;
import android.content.pm.PackageManager;
import android.os.Environment;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Rust engine graphics API selection.
 *
 * The embedded Horizon engine has BOTH a Vulkan backend and an
 * OpenGL ES backend. It reads the choice from "sunrise-graphics.txt"
 * (line "graphicsApi:opengl|vulkan|auto") in its instance folder, and a
 * "renderer" value ("open-gl" / "vulkan-compatibility" / "vulkan") in
 * "android-launcher.json" in its game folder. Axero writes the same
 * choice to "horizon-graphics.txt" as well, before PLAY.
 *
 * PowerVR GE8320 (Redmi A2+, Helio G36) supports OpenGL ES 3.2 but its
 * Vulkan driver is limited and known to crash/black-screen in this
 * engine, so Axero defaults Rust Mode to OpenGL ES on such devices.
 */
public final class RustGraphicsConfig {
    public static final String API_AUTO = "auto";
    public static final String API_OPENGL = "opengl";
    public static final String API_VULKAN = "vulkan";

    private RustGraphicsConfig() {}

    public static boolean hasVulkan(Context context) {
        PackageManager pm = context.getPackageManager();
        return pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
                || pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION);
    }

    /** OpenGL ES version reported by the device, e.g. 3.2; 0 if unknown. */
    public static double glEsVersion(Context context) {
        try {
            ActivityManager am = (ActivityManager)
                    context.getSystemService(Context.ACTIVITY_SERVICE);
            ConfigurationInfo info = am.getDeviceConfigurationInfo();
            if (info == null) return 0;
            int v = info.reqGlEsVersion;
            return ((v >> 16) & 0xffff) + ((v & 0xffff) / 10.0);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Returns an English problem message if the selected API cannot work
     * on this device, or null if it is fine to launch.
     */
    public static String checkProblem(Context context, String api) {
        if (API_VULKAN.equals(api) && !hasVulkan(context)) {
            return "Rust Mode is set to Vulkan, but this phone's GPU does not "
                    + "report Vulkan support, so the game would show a black "
                    + "screen. Switch Graphics API to OpenGL ES 3.2 in Rust "
                    + "Settings, or play in Java Mode instead.";
        }
        if (API_OPENGL.equals(api) && glEsVersion(context) > 0
                && glEsVersion(context) < 3.0) {
            return "Rust Mode is set to OpenGL, but this phone only reports "
                    + "OpenGL ES " + glEsVersion(context) + " (3.0+ needed), so "
                    + "the game would show a black screen. Try Vulkan in Rust "
                    + "Settings, or play in Java Mode instead.";
        }
        return null;
    }

    /** Writes the engine graphics choice to every folder it may read. */
    public static void apply(Context context, String api) {
        for (File gameFolder : gameFolders(context)) {
            try {
                writeLauncherRenderer(gameFolder, api);
                writeGraphicsFile(gameFolder, api, "sunrise-graphics.txt");
                writeGraphicsFile(gameFolder, api, "horizon-graphics.txt");
                File profiles = new File(gameFolder, "profiles");
                File[] dirs = profiles.listFiles(File::isDirectory);
                if (dirs != null) {
                    for (File profile : dirs) {
                        writeGraphicsFile(profile, api, "sunrise-graphics.txt");
                        writeGraphicsFile(profile, api, "horizon-graphics.txt");
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private static List<File> gameFolders(Context context) {
        List<File> folders = new ArrayList<>();
        folders.add(context.getFilesDir());
        try {
            File shared = new File(Environment.getExternalStorageDirectory(), "Starling"); // engine shared folder
            if (shared.isDirectory()) folders.add(shared);
        } catch (Exception ignored) {}
        return folders;
    }

    private static void writeGraphicsFile(File folder, String api, String name) throws Exception {
        folder.mkdirs();
        File file = new File(folder, name);
        StringBuilder out = new StringBuilder();
        boolean replaced = false;
        if (file.exists()) {
            String existing = new String(readAll(file), StandardCharsets.UTF_8);
            for (String line : existing.split("\n")) {
                if (line.startsWith("graphicsApi:")) {
                    if (!replaced) {
                        out.append("graphicsApi:").append(api).append('\n');
                        replaced = true;
                    }
                } else if (!line.trim().isEmpty()) {
                    out.append(line).append('\n');
                }
            }
        }
        if (!replaced) out.append("graphicsApi:").append(api).append('\n');
        writeAll(file, out.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void writeLauncherRenderer(File gameFolder, String api) throws Exception {
        gameFolder.mkdirs();
        File file = new File(gameFolder, "android-launcher.json");
        JSONObject json = new JSONObject();
        if (file.exists()) {
            try {
                json = new JSONObject(new String(readAll(file), StandardCharsets.UTF_8));
            } catch (Exception ignored) {}
        }
        String renderer;
        if (API_OPENGL.equals(api)) renderer = "open-gl";
        else if (API_VULKAN.equals(api)) renderer = "vulkan";
        else return; // auto: leave launcher choice to the engine
        json.put("renderer", renderer);
        writeAll(file, json.toString(2).getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] readAll(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int read = 0;
            while (read < data.length) {
                int n = in.read(data, read, data.length - read);
                if (n < 0) break;
                read += n;
            }
            return data;
        }
    }

    private static void writeAll(File file, byte[] data) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
    }
}
