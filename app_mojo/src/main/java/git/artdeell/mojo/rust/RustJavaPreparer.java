package git.artdeell.mojo.rust;

import android.content.Context;
import android.system.Os;
import android.util.Log;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;

/**
 * Pre-installs the exact Java runtime the Horizon/Starling engine
 * preparer expects, in the exact folder it checks, so its
 * "Downloading Java" screen never appears.
 *
 * The engine ignores JAVA_HOME for preparation: its preparer always
 * installs its own runtime at <private home>/preparer/jre25 and only
 * skips the download when <jre25>/.starling-runtime contains the
 * pinned archive SHA-256 (starling-account java.rs, v0.9.3). Axero
 * therefore downloads the same pinned EclipseJRE ARMv7 archive here,
 * with progress, verifies the hash, unpacks it there and writes the
 * marker. The engine then goes straight to preparing the game files.
 */
public final class RustJavaPreparer {
    private static final String TAG = "AxeroRustJava";
    static final String JRE_URL = "https://github.com/SouhardyaMaybe/"
            + "EclipseJRE/releases/download/jres-v1.0.0/"
            + "jre25-arm-20261009-release.tar.xz";
    static final String JRE_SHA256 =
            "528457305c073128b0e0e2478e2b0c41af1c92a0621061cce7ecccd66bdd103d";
    static final long JRE_SIZE = 26646332L;
    private static final String MARKER = ".starling-runtime";

    public interface Progress {
        void onProgress(String message, int percent);
    }

    private RustJavaPreparer() {}

    /** Folder the engine preparer checks: <engine home>/preparer/jre25. */
    public static File jreDir(Context context) {
        return new File(RustDirectLaunch.engineHome(context),
                "preparer/jre25");
    }

    /** True when the engine will skip its Java download. */
    public static boolean isInstalled(Context context) {
        File marker = new File(jreDir(context), MARKER);
        try {
            return marker.isFile()
                    && new String(Files.readAllBytes(marker.toPath()),
                            StandardCharsets.UTF_8).trim().equals(JRE_SHA256)
                    && new File(jreDir(context), "lib/libjli.so").isFile();
        } catch (IOException e) {
            return false;
        }
    }

    /** True once prepared resources exist; then no Java is needed. */
    public static boolean resourcesPrepared(Context context) {
        File home = RustDirectLaunch.engineHome(context);
        for (String name : new String[]{"resources/registries.json",
                "resources/sunrise-resources.json",
                "resources/horizon-resources.json"}) {
            if (new File(home, name).isFile()) return true;
        }
        return false;
    }

    /**
     * Download + verify + unpack the pinned runtime unless it is
     * already installed or the game resources are already prepared.
     */
    public static void ensureInstalled(Context context, Progress progress)
            throws IOException {
        if (isInstalled(context)) {
            progress.onProgress("Java 25 for Rust is ready.", 100);
            return;
        }
        if (resourcesPrepared(context)) {
            progress.onProgress("Game files already prepared.", 100);
            return;
        }
        File jre = jreDir(context);
        File preparer = jre.getParentFile();
        if (preparer != null && !preparer.isDirectory()
                && !preparer.mkdirs()) {
            throw new IOException("Cannot create " + preparer);
        }
        File archive = new File(preparer, "jre25.tar.xz");
        download(archive, progress);
        progress.onProgress("Java downloaded. Unpacking…", 100);
        unpack(archive, jre);
        //noinspection ResultOfMethodCallIgnored
        archive.delete();
        Files.write(new File(jre, MARKER).toPath(),
                JRE_SHA256.getBytes(StandardCharsets.UTF_8));
        if (!isInstalled(context)) {
            throw new IOException("Java unpacked but lib/libjli.so "
                    + "is missing; tap PLAY to try again.");
        }
        progress.onProgress("Java 25 for Rust is ready.", 100);
        Log.i(TAG, "Pre-installed engine Java at " + jre);
    }

    private static void download(File archive, Progress progress)
            throws IOException {
        File part = new File(archive.getPath() + ".part");
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                downloadOnce(part, progress);
                if (!part.renameTo(archive)) {
                    throw new IOException("Cannot save " + archive);
                }
                return;
            } catch (IOException e) {
                last = e;
                //noinspection ResultOfMethodCallIgnored
                part.delete();
                Log.w(TAG, "Java download attempt " + attempt
                        + " failed", e);
            }
        }
        throw last != null ? last
                : new IOException("Java download failed");
    }

    private static void downloadOnce(File part, Progress progress)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(JRE_URL).openConnection();
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "AxeroLauncher");
        int code = conn.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            throw new IOException("GitHub refused the Java download ("
                    + code + "). Try again in a few minutes.");
        }
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException(e);
        }
        long fetched = 0;
        byte[] buffer = new byte[65536];
        try (InputStream in = new BufferedInputStream(
                conn.getInputStream());
             OutputStream out = new FileOutputStream(part)) {
            int n;
            while ((n = in.read(buffer)) >= 0) {
                if (n == 0) continue;
                fetched += n;
                if (fetched > JRE_SIZE) {
                    throw new IOException("Java download is larger "
                            + "than expected; tap PLAY to retry.");
                }
                digest.update(buffer, 0, n);
                out.write(buffer, 0, n);
                int percent = (int) (fetched * 100 / JRE_SIZE);
                progress.onProgress("Downloading Java 25 for Rust… "
                        + (fetched / (1024 * 1024)) + " of "
                        + (JRE_SIZE / (1024 * 1024)) + " MB", percent);
            }
        } finally {
            conn.disconnect();
        }
        if (fetched != JRE_SIZE) {
            throw new IOException("Java download was cut off ("
                    + fetched + " of " + JRE_SIZE + " bytes).");
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) {
            hex.append(String.format("%02x", b));
        }
        if (!JRE_SHA256.equals(hex.toString())) {
            throw new IOException("Java download hash differs; "
                    + "tap PLAY to retry.");
        }
    }

    private static void unpack(File archive, File jre) throws IOException {
        File staging = new File(jre.getPath() + ".unpacking");
        deleteTree(staging);
        deleteTree(jre);
        if (!staging.mkdirs()) {
            throw new IOException("Cannot create " + staging);
        }
        byte[] buffer = new byte[65536];
        try (TarArchiveInputStream tar = new TarArchiveInputStream(
                new XZCompressorInputStream(
                        new BufferedInputStream(
                                new FileInputStream(archive))))) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextTarEntry()) != null) {
                String name = entry.getName();
                File dest = new File(staging, name).getCanonicalFile();
                if (!dest.getPath().startsWith(
                        staging.getCanonicalPath() + File.separator)
                        && !dest.equals(staging.getCanonicalFile())) {
                    throw new IOException("Java archive names " + name);
                }
                if (entry.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    dest.mkdirs();
                } else if (entry.isSymbolicLink()) {
                    File parent = dest.getParentFile();
                    if (parent != null) {
                        //noinspection ResultOfMethodCallIgnored
                        parent.mkdirs();
                    }
                    try {
                        Os.symlink(entry.getLinkName(), dest.getPath());
                    } catch (Throwable e) {
                        Log.w(TAG, "Symlink " + name + " failed", e);
                    }
                } else if (entry.isFile()) {
                    File parent = dest.getParentFile();
                    if (parent != null) {
                        //noinspection ResultOfMethodCallIgnored
                        parent.mkdirs();
                    }
                    try (OutputStream out = new FileOutputStream(dest)) {
                        int n;
                        while ((n = tar.read(buffer)) >= 0) {
                            if (n > 0) out.write(buffer, 0, n);
                        }
                    }
                    //noinspection ResultOfMethodCallIgnored
                    dest.setExecutable(
                            (entry.getMode() & 0111) != 0, false);
                }
            }
        }
        if (!staging.renameTo(jre)) {
            throw new IOException("Cannot move Java into " + jre);
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
