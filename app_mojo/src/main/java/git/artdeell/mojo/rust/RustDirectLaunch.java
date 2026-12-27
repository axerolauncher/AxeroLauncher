package git.artdeell.mojo.rust;

import android.content.Context;
import android.content.Intent;
import android.system.Os;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Direct Rust launch from the Mojo UI.
 *
 * Approach studied from Hyper Launcher (LGPL-3.0, forked from
 * MojoLauncher): the launcher pre-creates the engine home, an offline
 * account file and profile folders, sets direct-open environment flags,
 * and only then starts the game activity, so PLAY goes to the game
 * instead of a second launcher. No Hyper code is copied here; Axero
 * keeps its own Mojo UI, Mojo custom-controls import, hotspot and
 * TikTok LIVE features.
 *
 * The embedded engine is Starling v0.9.3 (PolyForm Shield + Additional
 * Terms, free open-source fork, based on Starling:
 * https://github.com/starling-client/starling). Its native library does
 * not read Hyper's HORIZON_OPEN_DIRECTLY flag (that flag belongs to
 * Hyper's own engine build), so Axero also sets the SUNRISE_* variables
 * this engine does read and pre-creates everything its setup needs
 * except the one-time game-file download, which only the engine can do
 * (it fetches Mojang files and prepares them with a temporary Java
 * runtime). That download happens inside the game screen once; after
 * it, Rust PLAY opens the game directly.
 */
public final class RustDirectLaunch {
    private static final String TAG = "AxeroRustDirect";

    private RustDirectLaunch() {}

    /** Engine home inside Axero storage (same folder the engine uses). */
    public static File engineHome(Context context) {
        return context.getFilesDir();
    }

    /** True once the engine has downloaded/prepared the game files. */
    public static boolean isGamePrepared(Context context) {
        File home = engineHome(context);
        // The prepared game data is hundreds of MB; a fresh home with
        // only Axero's pre-created profile/accounts is a few KB.
        return folderSize(new File(home, "profiles")) > 50L * 1024 * 1024
                || folderSize(new File(home, "assets")) > 50L * 1024 * 1024;
    }

    private static long folderSize(File dir) {
        long total = 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        for (File f : files) {
            total += f.isDirectory() ? folderSize(f) : f.length();
            if (total > 60L * 1024 * 1024) return total;
        }
        return total;
    }

    /**
     * Pre-create profile, offline account and graphics config so the
     * engine setup screen has nothing left to ask except the one-time
     * game-file download. Existing files are never overwritten, so a
     * Microsoft sign-in done inside the engine stays untouched.
     */
    public static void prepareProfile(Context context) {
        File home = engineHome(context);
        try {
            File profile = new File(home, "profiles/profile-1");
            for (String sub : new String[]{"worlds", "mods", "resourcepacks", "shaders"}) {
                //noinspection ResultOfMethodCallIgnored
                new File(profile, sub).mkdirs();
            }
            for (String sub : new String[]{"accounts", "config", "assets", "saves"}) {
                //noinspection ResultOfMethodCallIgnored
                new File(home, sub).mkdirs();
            }
            File accounts = new File(home, "accounts.json");
            if (!accounts.exists()) {
                JSONObject account = new JSONObject();
                account.put("uuid", "00000000000000000000000000000000");
                account.put("name", "Player");
                account.put("token", "0");
                account.put("type", "local");
                JSONObject root = new JSONObject();
                root.put("accounts", new JSONArray().put(account));
                root.put("selected", "00000000000000000000000000000000");
                write(accounts, root.toString(2));
                File copy = new File(home, "accounts/accounts.json");
                if (!copy.exists()) write(copy, root.toString(2));
            }
        } catch (Exception e) {
            Log.w(TAG, "Profile pre-create failed", e);
        }
    }

    /** Intent extras the engine family reads for direct launch. */
    public static void addExtras(Context context, Intent game) {
        String home = engineHome(context).getAbsolutePath();
        game.putExtra("dev.horizon.android.extra.ENGINE_HOME", home);
        game.putExtra("dev.horizon.android.extra.GAME_DIR", home);
        game.putExtra("dev.horizon.android.extra.ACCOUNT_NAME", "Player");
        game.putExtra("dev.horizon.android.extra.ACCOUNT_TYPE", "local");
        game.putExtra("axero_rust_direct", true);
    }

    /**
     * Called from AxeroComponentFactory in the :rust_game process,
     * before the engine activity (and its native library) is created,
     * so the flags are in place when the engine starts.
     */
    public static void applyEnvironment(Context context) {
        String home = engineHome(context).getAbsolutePath();
        String cache = context.getCacheDir().getAbsolutePath();
        set("HORIZON_OPEN_DIRECTLY", "1");
        set("HORIZON_AUTOPLAY", "1");
        set("HORIZON_HOME", home);
        set("HORIZON_PRIVATE", home);
        set("HORIZON_GAME_DIR", home);
        set("SUNRISE_HOME", home);
        set("SUNRISE_PRIVATE", home);
        set("SUNRISE_MINECRAFT_DIR", home);
        set("SUNRISE_GRAPHICS_API", "opengl");
        set("HORIZON_ACCOUNT_NAME", "Player");
        set("HORIZON_ACCOUNT_TYPE", "local");
        set("HORIZON_TELEMETRY_URL", "off");
        set("SUNRISE_TELEMETRY_URL", "off");
        set("SUNRISE_NO_DISCORD", "1");
        set("TMPDIR", cache);
        set("XDG_RUNTIME_DIR", cache);
        try {
            Os.setenv("RUST_MIN_STACK", "8388608", false);
        } catch (Throwable ignored) {}
    }

    private static void set(String key, String value) {
        try {
            Os.setenv(key, value, true);
        } catch (Throwable ignored) {}
    }

    private static void write(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
