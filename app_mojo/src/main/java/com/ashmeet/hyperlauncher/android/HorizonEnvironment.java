package com.ashmeet.hyperlauncher.android;

import android.content.Context;
import android.content.Intent;
import android.system.Os;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import git.artdeell.mojo.rust.RustGraphicsConfig;

/**
 * Prepares the Horizon (Rust Edition) engine home, account file and
 * environment before the native engine library is loaded, so PLAY goes
 * straight into the game instead of a setup screen.
 *
 * Adapted for AxeroLauncher from the direct-launch approach of
 * Hyper Launcher v3 by Ashmeet (https://github.com/ashmeet-op/Hyper_Launcher_v3),
 * which is licensed under LGPL-3.0. This is an independent Java
 * implementation written for Axero; AxeroLauncher itself is a fork of
 * MojoLauncher (LGPL-3.0, based on PojavLauncher).
 */
public final class HorizonEnvironment {
    private static final String TAG = "AxeroHorizon";

    private HorizonEnvironment() {}

    public static void apply(Context context, Intent intent) {
        File home = new File(firstExtra(intent, HyperActivity.EXTRA_ENGINE_HOME,
                context.getFilesDir().getAbsolutePath())).getAbsoluteFile();
        File gameDir = new File(firstExtra(intent, HyperActivity.EXTRA_GAME_DIR,
                home.getAbsolutePath())).getAbsoluteFile();
        //noinspection ResultOfMethodCallIgnored
        home.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        gameDir.mkdirs();

        keepGameRunningOnFocusLoss(gameDir);

        String cache = context.getCacheDir().getAbsolutePath();
        set("HORIZON_HOME", home.getPath());
        set("HORIZON_PRIVATE", home.getPath());
        set("HORIZON_GAME_DIR", gameDir.getPath());
        set("SUNRISE_HOME", home.getPath());
        set("SUNRISE_PRIVATE", home.getPath());
        set("SUNRISE_MINECRAFT_DIR", gameDir.getPath());
        set("XDG_RUNTIME_DIR", cache);
        set("TMPDIR", cache);
        set("HORIZON_OPEN_DIRECTLY", "1");
        set("HORIZON_AUTOPLAY", "1");
        set("HORIZON_QUICK_PLAY_WORLD",
                extra(intent, HyperActivity.EXTRA_QUICK_PLAY_WORLD));
        set("HORIZON_QUICK_PLAY_SERVER",
                extra(intent, HyperActivity.EXTRA_QUICK_PLAY_SERVER));

        String name = firstExtra(intent, HyperActivity.EXTRA_ACCOUNT_NAME, "Player");
        String uuid = firstExtra(intent, HyperActivity.EXTRA_ACCOUNT_UUID,
                "00000000-0000-0000-0000-000000000000");
        String token = firstExtra(intent, HyperActivity.EXTRA_ACCOUNT_TOKEN, "0");
        String type = firstExtra(intent, HyperActivity.EXTRA_ACCOUNT_TYPE, "local");

        ensureAccountsJson(home, name, uuid, token, type);

        for (String sub : new String[]{uuid, name, "accounts", "accounts/" + uuid,
                ".minecraft", "config", "profiles/profile-1/worlds",
                "profiles/profile-1/mods", "profiles/profile-1/resourcepacks",
                "profiles/profile-1/shaders"}) {
            //noinspection ResultOfMethodCallIgnored
            new File(home, sub).mkdirs();
        }
        for (String sub : new String[]{"assets", "resourcepacks", "mods", "saves"}) {
            //noinspection ResultOfMethodCallIgnored
            new File(gameDir, sub).mkdirs();
        }

        set("HORIZON_ACCOUNT_NAME", name);
        set("HORIZON_PLAYER_NAME", name);
        set("HORIZON_ACCOUNT_UUID", uuid);
        set("HORIZON_ACCOUNT_TOKEN", token);
        set("HORIZON_ACCOUNT_TYPE", type);
        set("HORIZON_ACCOUNTS", "1");
        set("HORIZON_SKIN_PATH", extra(intent, HyperActivity.EXTRA_SKIN_PATH));
        set("HORIZON_CAPE_PATH", extra(intent, HyperActivity.EXTRA_CAPE_PATH));
        set("HORIZON_TELEMETRY_URL", "off");
        set("SUNRISE_TELEMETRY_URL", "off");
        set("HORIZON_NO_DISCORD", "1");
        set("SUNRISE_NO_DISCORD", "1");

        File locks = new File(context.getCacheDir(), "horizon-world-locks");
        //noinspection ResultOfMethodCallIgnored
        locks.mkdirs();
        set("HORIZON_LOCK_DIR", locks.getAbsolutePath());

        // Graphics choice: Axero defaults to OpenGL ES 3.2 (PowerVR).
        String api = normalizeApi(extra(intent, HyperActivity.EXTRA_RENDERER));
        set("HORIZON_RENDERER", api);
        set("HORIZON_GRAPHICS_API", api);
        set("SUNRISE_GRAPHICS_API", api);
        try {
            RustGraphicsConfig.apply(context, api);
        } catch (Throwable e) {
            Log.w(TAG, "Could not write graphics config", e);
        }

        // Always point the engine at the Java 25 runtime home, like
        // Hyper Launcher does. Axero installs Internal-25 before PLAY
        // (see RustEditionActivity), so the engine finds Java there
        // instead of downloading it itself.
        File javaHome = findJavaHome(context);
        if (javaHome == null) {
            File dataDir = context.getFilesDir().getParentFile();
            File base = dataDir != null ? dataDir : context.getFilesDir();
            javaHome = new File(base, "runtimes/Internal-25");
        }
        set("HORIZON_JAVA_HOME", javaHome.getAbsolutePath());
        set("STARLING_JAVA_HOME", javaHome.getAbsolutePath());
        set("HYPER_HORIZON_JAVA_HOME", javaHome.getAbsolutePath());
        set("JAVA_HOME", javaHome.getAbsolutePath());
        set("HOME", home.getPath());
        // The engine preparer sets its own Java env when it runs;
        // keep LD_LIBRARY_PATH to the runtime lib folder only. Adding
        // lib/server makes the Java launcher try to run bin/java
        // again, which an app may not do (engine preparer note).
        String nativeLibDir = context.getApplicationInfo().nativeLibraryDir;
        set("LD_LIBRARY_PATH",
                new File(javaHome, "lib").getAbsolutePath() + ":"
                + nativeLibDir);
        String path = System.getenv("PATH");
        set("PATH", new File(javaHome, "bin").getAbsolutePath()
                + (path == null ? "" : ":" + path));

        writeExtrasFile(gameDir);
    }

    private static String normalizeApi(String renderer) {
        if (renderer == null) return RustGraphicsConfig.API_OPENGL;
        String value = renderer.toLowerCase(java.util.Locale.US);
        if (value.contains("vulkan")) return RustGraphicsConfig.API_VULKAN;
        if (value.contains("auto")) return RustGraphicsConfig.API_AUTO;
        return RustGraphicsConfig.API_OPENGL;
    }

    /**
     * Axero/Mojo runtimes live in <app data>/runtimes/Internal-<version>.
     * Prefer Java 25 (what the engine preparation expects), then 21/17.
     * Returns null when no runtime is installed yet; the engine then
     * prepares/downloads what it needs itself.
     */
    private static File findJavaHome(Context context) {
        // The exact runtime Axero pre-installs for the engine
        // preparer (preparer/jre25) wins when present.
        File preparerJre = new File(context.getFilesDir(),
                "preparer/jre25");
        if (new File(preparerJre, "lib/libjli.so").exists()) {
            return preparerJre;
        }
        File dataDir = context.getFilesDir().getParentFile();
        File[] bases = dataDir == null
                ? new File[]{context.getFilesDir()}
                : new File[]{dataDir, context.getFilesDir()};
        for (String version : new String[]{"Internal-25", "Internal-21", "Internal-17"}) {
            for (File base : bases) {
                File candidate = new File(base, "runtimes/" + version);
                if (new File(candidate, "bin/java").exists()
                        || new File(candidate, "release").exists()) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static void writeExtrasFile(File gameDir) {
        try {
            File extras = new File(gameDir, "horizon-extras.txt");
            String content = extras.exists()
                    ? new String(readAll(extras), StandardCharsets.UTF_8) : "";
            StringBuilder add = new StringBuilder();
            if (!content.contains("showControlHub")) add.append("showControlHub:false\n");
            if (!content.contains("keypadEnabled")) add.append("keypadEnabled:false\n");
            if (add.length() > 0) {
                try (FileOutputStream out = new FileOutputStream(extras, true)) {
                    out.write(add.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not write horizon-extras.txt", e);
        }
    }

    private static void keepGameRunningOnFocusLoss(File gameDir) {
        try {
            File options = new File(gameDir, "options.txt");
            if (!options.exists()) return;
            String content = new String(readAll(options), StandardCharsets.UTF_8);
            String updated = content.replaceAll("(?m)^pauseOnLostFocus:.*$",
                    "pauseOnLostFocus:false");
            // The narrator is unsupported on Android in this engine;
            // keep it off so startup does not try to load it.
            updated = updated.replaceAll("(?m)^narrator:.*$", "narrator:0");
            if (!updated.equals(content)) {
                try (FileOutputStream out = new FileOutputStream(options)) {
                    out.write(updated.getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not update options.txt", e);
        }
    }

    /**
     * Writes the offline account file the engine reads, in the engine
     * home and in home/accounts/. An existing file that already holds a
     * Microsoft account (signed in inside the engine) is left untouched.
     */
    private static void ensureAccountsJson(File home, String name, String uuid,
                                           String token, String type) {
        try {
            String cleanUuid = uuid.replace("-", "").toLowerCase(java.util.Locale.US);
            if (cleanUuid.length() != 32) {
                cleanUuid = "00000000000000000000000000000000";
            }
            JSONObject account = new JSONObject();
            account.put("uuid", cleanUuid);
            account.put("name", name);
            account.put("token", token);
            account.put("type", type);
            JSONObject root = new JSONObject();
            root.put("accounts", new JSONArray().put(account));
            root.put("selected", cleanUuid);
            String text = root.toString(2);

            File accountsDir = new File(home, "accounts");
            //noinspection ResultOfMethodCallIgnored
            accountsDir.mkdirs();
            for (File file : new File[]{new File(home, "accounts.json"),
                    new File(accountsDir, "accounts.json")}) {
                if (hasMicrosoftAccount(file)) continue;
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not write accounts.json", e);
        }
    }

    private static boolean hasMicrosoftAccount(File file) {
        try {
            if (!file.exists()) return false;
            JSONObject root = new JSONObject(
                    new String(readAll(file), StandardCharsets.UTF_8));
            JSONArray accounts = root.optJSONArray("accounts");
            if (accounts == null) return false;
            for (int i = 0; i < accounts.length(); i++) {
                String type = accounts.optJSONObject(i) == null ? ""
                        : accounts.optJSONObject(i).optString("type", "");
                if ("msa".equals(type) || "microsoft".equalsIgnoreCase(type)) {
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static String extra(Intent intent, String key) {
        if (intent == null) return null;
        String value = intent.getStringExtra(key);
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static String firstExtra(Intent intent, String key, String fallback) {
        String value = extra(intent, key);
        return value == null ? fallback : value;
    }

    private static void set(String key, String value) {
        try {
            if (value == null) Os.unsetenv(key);
            else Os.setenv(key, value, true);
        } catch (Throwable e) {
            Log.w(TAG, "Could not set " + key, e);
        }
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
}
