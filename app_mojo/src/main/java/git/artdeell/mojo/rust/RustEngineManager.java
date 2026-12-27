package git.artdeell.mojo.rust;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Build;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import dalvik.system.DexClassLoader;

/**
 * Embedded Rust Edition engine (Starling, the Android port of Horizon:
 * Minecraft: Java Edition 26.3 rewritten in Rust).
 *
 * The engine runs INSIDE AxeroLauncher: no separate app is installed or
 * opened. Release builds bundle the unmodified engine components (dex +
 * native libraries per ABI + game-preparation assets) inside the Axero
 * APK at build time from the pinned official Starling release (see
 * .github/workflows/android.yml); on first Rust launch they are extracted
 * to Axero's own internal storage and loaded in-process through a
 * DexClassLoader (see AxeroComponentFactory). If a build has no bundled
 * engine for this CPU, the same pinned release is downloaded into Axero's
 * own storage instead and extracted the same way - still never installed
 * as a separate app.
 *
 * License: Starling is PolyForm Shield 1.0.0 + Starling Additional Terms.
 * AxeroLauncher is a free, open-source fork that states it is based on
 * Starling and links to https://github.com/starling-client/starling, as
 * the Additional Terms' free-fork section requires.
 * Required Notice: Copyright The Starling contributors
 * (https://github.com/starling-client/starling)
 *
 * No Mojang files are bundled; the player signs in inside the engine with
 * their own Microsoft account that owns Minecraft: Java Edition.
 */
public final class RustEngineManager {
    private static final String TAG = "AxeroRustEngine";
    public static final String ENGINE_VERSION = "0.9.3";
    public static final String ENGINE_PACKAGE = "io.github.juanluci.starling";
    public static final String GAME_ACTIVITY = ENGINE_PACKAGE + ".GameActivity";

    private static volatile ClassLoader sClassLoader;

    private RustEngineManager() {}

    /** Pinned official Starling v0.9.3 release asset for one ABI. */
    public static final class EngineBuild {
        public final String abi;
        public final String fileName;
        public final long sizeBytes;
        public final String sha256;
        EngineBuild(String abi, long sizeBytes, String sha256) {
            this.abi = abi;
            this.fileName = "starling-" + ENGINE_VERSION + "-" + abi + ".apk";
            this.sizeBytes = sizeBytes;
            this.sha256 = sha256;
        }
        public String url() {
            return "https://github.com/starling-client/starling/releases/download/v"
                    + ENGINE_VERSION + "/" + fileName;
        }
    }

    // GitHub release digests for starling-client/starling v0.9.3 (2026-12-17).
    public static EngineBuild pickBuild() {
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

    public static File engineDir(Context context) {
        return new File(context.getFilesDir(), "rust-engine/" + ENGINE_VERSION);
    }

    public static File dexFile(Context context) {
        return new File(engineDir(context), "classes.dex");
    }

    public static File libDir(Context context) {
        EngineBuild build = pickBuild();
        return new File(engineDir(context), "lib/" + (build == null ? "none" : build.abi));
    }

    /** Engine extracted and ready to load in-process. */
    public static boolean isReady(Context context) {
        return dexFile(context).isFile()
                && new File(libDir(context), "libsunrise_android.so").isFile()
                && new File(engineDir(context), ".ready").isFile();
    }

    /** True when this APK bundles the engine for this CPU (no download). */
    public static boolean isBundled(Context context) {
        EngineBuild build = pickBuild();
        if (build == null) return false;
        try {
            String[] names = context.getAssets().list("rust-engine/" + build.abi);
            return names != null && names.length > 0;
        } catch (IOException e) {
            return false;
        }
    }

    public interface Progress {
        void onProgress(String message, int percent);
    }

    /**
     * Make the engine ready: extract the bundled components, or (builds
     * without a bundled engine for this CPU) download the pinned official
     * release into Axero storage, verify SHA-256, and extract it there.
     * Blocking; call from a background thread.
     */
    public static void ensureEngine(Context context, Progress progress) throws IOException {
        if (isReady(context)) return;
        EngineBuild build = pickBuild();
        if (build == null) throw new IOException("No Rust engine build for this CPU");
        File dir = engineDir(context);
        File lib = libDir(context);
        if (!lib.mkdirs() && !lib.isDirectory()) throw new IOException("Cannot create engine folder");

        if (isBundled(context)) {
            if (progress != null) progress.onProgress("Preparing Rust engine inside Axero…", 10);
            extractBundled(context, build, dir, lib);
        } else {
            downloadAndExtract(context, build, dir, lib, progress);
        }
        File marker = new File(dir, ".ready");
        try (OutputStream out = new FileOutputStream(marker)) {
            out.write((ENGINE_VERSION + " " + build.abi).getBytes("UTF-8"));
        }
        if (progress != null) progress.onProgress("Rust engine ready", 100);
    }

    private static void extractBundled(Context context, EngineBuild build, File dir, File lib)
            throws IOException {
        AssetManager assets = context.getAssets();
        copyAsset(assets, "rust-engine/classes.dex", dexFile(context));
        String prefix = "rust-engine/" + build.abi + "/";
        String[] names = assets.list("rust-engine/" + build.abi);
        if (names == null) throw new IOException("Bundled engine missing for " + build.abi);
        for (String name : names) {
            copyAsset(assets, prefix + name, new File(lib, name));
        }
    }

    private static void copyAsset(AssetManager assets, String asset, File dest) throws IOException {
        try (InputStream in = assets.open(asset);
             OutputStream out = new FileOutputStream(dest)) {
            copy(in, out);
        }
    }

    private static void downloadAndExtract(Context context, EngineBuild build, File dir, File lib,
                                           Progress progress) throws IOException {
        File apk = new File(context.getCacheDir(), build.fileName);
        if (progress != null) progress.onProgress("Downloading Rust engine into Axero…", 0);
        HttpURLConnection conn = (HttpURLConnection) new URL(build.url()).openConnection();
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(60000);
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             OutputStream out = new FileOutputStream(apk)) {
            byte[] buffer = new byte[1 << 16];
            long done = 0;
            for (int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
                done += n;
                if (progress != null && build.sizeBytes > 0) {
                    progress.onProgress("Downloading Rust engine into Axero…",
                            (int) (done * 80 / build.sizeBytes));
                }
            }
        } finally {
            conn.disconnect();
        }
        String digest = sha256(apk);
        if (!build.sha256.equalsIgnoreCase(digest)) {
            //noinspection ResultOfMethodCallIgnored
            apk.delete();
            throw new IOException("Engine download checksum mismatch, deleted");
        }
        if (progress != null) progress.onProgress("Preparing Rust engine inside Axero…", 85);
        String libPrefix = "lib/" + build.abi + "/";
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(apk)))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                File dest = null;
                if (name.equals("classes.dex")) {
                    dest = dexFile(context);
                } else if (name.startsWith(libPrefix) && name.endsWith(".so")) {
                    dest = new File(lib, name.substring(libPrefix.length()));
                }
                if (dest != null && !entry.isDirectory()) {
                    try (OutputStream out = new FileOutputStream(dest)) {
                        copy(zip, out);
                    }
                }
                zip.closeEntry();
            }
        } finally {
            // The downloaded package is never installed; only its engine
            // components stay, inside Axero's own storage.
            //noinspection ResultOfMethodCallIgnored
            apk.delete();
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[1 << 16];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
                byte[] buffer = new byte[1 << 16];
                for (int n; (n = in.read(buffer)) > 0; ) digest.update(buffer, 0, n);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format(Locale.US, "%02x", b));
            return hex.toString();
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    /**
     * Class loader for the embedded engine's dex, with its native library
     * folder. Used by AxeroComponentFactory to instantiate the engine's
     * activity/service/provider classes inside Axero's process.
     */
    public static ClassLoader classLoader(Context context) {
        ClassLoader loader = sClassLoader;
        if (loader != null) return loader;
        synchronized (RustEngineManager.class) {
            if (sClassLoader == null) {
                File optimized = new File(engineDir(context), "dexopt");
                //noinspection ResultOfMethodCallIgnored
                optimized.mkdirs();
                sClassLoader = new DexClassLoader(
                        dexFile(context).getAbsolutePath(),
                        optimized.getAbsolutePath(),
                        libDir(context).getAbsolutePath(),
                        context.getClassLoader());
                Log.i(TAG, "Rust engine class loader ready");
            }
            return sClassLoader;
        }
    }
}
