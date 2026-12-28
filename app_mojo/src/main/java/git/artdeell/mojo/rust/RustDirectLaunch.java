package git.artdeell.mojo.rust;

import android.content.Context;
import android.content.Intent;

import com.ashmeet.hyperlauncher.android.HorizonEnvironment;
import com.ashmeet.hyperlauncher.android.HyperActivity;

import java.io.File;

/**
 * Direct Rust launch from the Mojo UI.
 *
 * PLAY prepares the engine home, offline account and graphics choice,
 * then starts the engine host activity directly. The launch approach
 * follows Hyper Launcher v3 (LGPL-3.0,
 * https://github.com/ashmeet-op/Hyper_Launcher_v3): environment and
 * account files are in place before the native Horizon engine library
 * loads, so there is no second launcher or setup screen. The engine
 * still downloads and prepares the Minecraft game files itself on the
 * first start (~2 GB free space, once); after that PLAY opens the
 * game directly. Axero keeps its own Mojo UI and settings.
 */
public final class RustDirectLaunch {
    private RustDirectLaunch() {}

    /** Engine home inside Axero storage. */
    public static File engineHome(Context context) {
        return context.getFilesDir();
    }

    /** True once the engine has downloaded/prepared the game files. */
    public static boolean isGamePrepared(Context context) {
        File home = engineHome(context);
        return folderSize(new File(home, "profiles")) > 50L * 1024 * 1024
                || folderSize(new File(home, "assets")) > 50L * 1024 * 1024
                || folderSize(new File(home, ".minecraft")) > 50L * 1024 * 1024;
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
     * Pre-create profile folders, offline account and graphics config
     * so the engine has nothing to ask before the game. An existing
     * Microsoft sign-in inside the engine is never overwritten.
     */
    public static void prepareProfile(Context context) {
        Intent intent = new Intent();
        addExtras(context, intent);
        HorizonEnvironment.apply(context, intent);
    }

    /** Intent extras the engine host activity reads for direct launch. */
    public static void addExtras(Context context, Intent game) {
        String home = engineHome(context).getAbsolutePath();
        game.putExtra(HyperActivity.EXTRA_ENGINE_HOME, home);
        game.putExtra(HyperActivity.EXTRA_GAME_DIR, home);
        game.putExtra(HyperActivity.EXTRA_ACCOUNT_NAME, "Player");
        game.putExtra(HyperActivity.EXTRA_ACCOUNT_UUID,
                "00000000-0000-0000-0000-000000000000");
        game.putExtra(HyperActivity.EXTRA_ACCOUNT_TOKEN, "0");
        game.putExtra(HyperActivity.EXTRA_ACCOUNT_TYPE, "local");
        game.putExtra(HyperActivity.EXTRA_RENDERER,
                AxeroMode.rustGraphicsApi(context));
        game.putExtra("axero_rust_direct", true);
    }
}
