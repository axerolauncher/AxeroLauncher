package git.artdeell.mojo.rust;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Checks the Java runtime and game files before Rust PLAY, repairs
 * what can be repaired (executable bits, lib/server/libjvm.so), and
 * writes a log Stephen can send: Downloads/AxeroRustLog.txt.
 */
public final class RustDiagnostics {
    private static final String TAG = "AxeroRustDiag";

    private RustDiagnostics() {}

    public static File javaHome(Context context) {
        File dataDir = context.getFilesDir().getParentFile();
        File base = dataDir != null ? dataDir : context.getFilesDir();
        return new File(base, "runtimes/Internal-25");
    }

    /** Runs checks + repairs, writes the log, returns a short summary. */
    public static String checkAndLog(Context context) {
        StringBuilder log = new StringBuilder();
        log.append("AxeroLauncher Rust diagnostics\n");
        log.append("Time: ").append(new SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append('\n');
        log.append("Device: ").append(Build.MANUFACTURER).append(' ')
                .append(Build.MODEL).append('\n');
        log.append("Android: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        log.append("ABIs: ").append(java.util.Arrays.toString(
                Build.SUPPORTED_ABIS)).append('\n');

        File home = javaHome(context);
        log.append("JAVA_HOME: ").append(home.getAbsolutePath()).append('\n');
        log.append("Runtime exists: ").append(home.isDirectory()).append('\n');

        String release = readText(new File(home, "release"), 2000);
        log.append("release JAVA_VERSION: ")
                .append(extract(release, "JAVA_VERSION=\"")).append('\n');
        log.append("release OS_ARCH: ")
                .append(extract(release, "OS_ARCH=\"")).append('\n');

        File javaBin = new File(home, "bin/java");
        log.append("bin/java exists: ").append(javaBin.exists())
                .append(" size=").append(javaBin.length()).append('\n');
        repairExecutableBits(home, log);
        log.append("bin/java executable: ").append(javaBin.canExecute()).append('\n');

        File clientJvm = new File(home, "lib/client/libjvm.so");
        File serverJvm = new File(home, "lib/server/libjvm.so");
        log.append("lib/client/libjvm.so: ").append(clientJvm.exists())
                .append(" size=").append(clientJvm.length()).append('\n');
        log.append("lib/server/libjvm.so: ").append(serverJvm.exists())
                .append(" size=").append(serverJvm.length()).append('\n');
        if (!serverJvm.exists() && clientJvm.exists()) {
            boolean copied = copyFile(clientJvm, serverJvm);
            log.append("Repair lib/server/libjvm.so copy: ").append(copied).append('\n');
        }
        log.append("lib/modules exists: ")
                .append(new File(home, "lib/modules").exists()).append('\n');
        log.append("lib/libjli.so exists: ")
                .append(new File(home, "lib/libjli.so").exists()).append('\n');
        log.append("Runtime folder size MB: ")
                .append(folderSize(home) / (1024 * 1024)).append('\n');

        String versionOut = runJavaVersion(context, home, log);
        boolean javaOk = versionOut.contains("25");
        log.append("java -version OK (25): ").append(javaOk).append('\n');

        File engineHome = RustDirectLaunch.engineHome(context);
        log.append("Engine home: ").append(engineHome.getAbsolutePath()).append('\n');
        log.append("Engine home size MB: ")
                .append(folderSize(engineHome) / (1024 * 1024)).append('\n');
        File starling = new File(Environment.getExternalStorageDirectory(), "Starling");
        log.append("External Starling folder: ").append(starling.getAbsolutePath())
                .append(" exists=").append(starling.isDirectory())
                .append(" sizeMB=").append(folderSize(starling) / (1024 * 1024))
                .append('\n');
        log.append("accounts.json exists: ")
                .append(new File(engineHome, "accounts.json").exists()).append('\n');
        log.append("options.txt exists: ")
                .append(new File(engineHome, "options.txt").exists()).append('\n');

        String text = log.toString();
        writeLog(context, text);
        Log.i(TAG, text);
        return (javaOk ? "Java 25 OK" : "Java check FAILED")
                + " | runtime " + (folderSize(home) / (1024 * 1024)) + " MB"
                + " | game " + (folderSize(engineHome) / (1024 * 1024)) + " MB"
                + " | log: Downloads/AxeroRustLog.txt";
    }

    private static void repairExecutableBits(File home, StringBuilder log) {
        File bin = new File(home, "bin");
        File[] files = bin.listFiles();
        int fixed = 0;
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && !f.canExecute() && f.setExecutable(true, false)) fixed++;
            }
        }
        File jexec = new File(home, "lib/jexec");
        if (jexec.exists() && !jexec.canExecute()) jexec.setExecutable(true, false);
        log.append("Executable bits repaired in bin/: ").append(fixed).append('\n');
    }

    private static String runJavaVersion(Context context, File home,
                                         StringBuilder log) {
        File javaBin = new File(home, "bin/java");
        if (!javaBin.exists()) {
            log.append("java -version: bin/java missing\n");
            return "";
        }
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    javaBin.getAbsolutePath(), "-version");
            pb.redirectErrorStream(true);
            pb.environment().put("JAVA_HOME", home.getAbsolutePath());
            pb.environment().put("HOME", RustDirectLaunch.engineHome(context)
                    .getAbsolutePath());
            pb.environment().put("LD_LIBRARY_PATH",
                    new File(home, "lib").getAbsolutePath() + ":"
                    + new File(home, "lib/client").getAbsolutePath() + ":"
                    + new File(home, "lib/server").getAbsolutePath() + ":"
                    + context.getApplicationInfo().nativeLibraryDir);
            Process process = pb.start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(),
                            StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    out.append(line).append('\n');
                    if (out.length() > 2000) break;
                }
            }
            boolean done = process.waitFor(20, TimeUnit.SECONDS);
            if (!done) process.destroyForcibly();
            log.append("java -version exit: ")
                    .append(done ? process.exitValue() : "timeout").append('\n');
            log.append("java -version output:\n").append(out);
            return out.toString();
        } catch (Throwable e) {
            log.append("java -version error: ").append(e).append('\n');
            return "";
        }
    }

    private static void writeLog(Context context, String text) {
        File[] dirs = {
                Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS),
                context.getExternalFilesDir(null),
                context.getFilesDir()
        };
        for (File dir : dirs) {
            if (dir == null) continue;
            try {
                if (!dir.exists()) dir.mkdirs();
                try (FileWriter out = new FileWriter(
                        new File(dir, "AxeroRustLog.txt"), false)) {
                    out.write(text);
                }
            } catch (Throwable ignored) {}
        }
    }

    public static File logFile(Context context) {
        File downloads = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "AxeroRustLog.txt");
        return downloads.exists() ? downloads
                : new File(context.getFilesDir(), "AxeroRustLog.txt");
    }

    private static boolean copyFile(File from, File to) {
        try {
            File parent = to.getParentFile();
            if (parent != null) parent.mkdirs();
            try (FileInputStream in = new FileInputStream(from);
                 FileOutputStream out = new FileOutputStream(to)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            }
            return to.exists() && to.length() == from.length();
        } catch (Throwable e) {
            return false;
        }
    }

    private static String readText(File file, int max) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) Math.min(file.length(), max)];
            int n = in.read(data);
            return n > 0 ? new String(data, 0, n, StandardCharsets.UTF_8) : "";
        } catch (Throwable e) {
            return "";
        }
    }

    private static String extract(String text, String prefix) {
        int start = text.indexOf(prefix);
        if (start < 0) return "(missing)";
        start += prefix.length();
        int end = text.indexOf('"', start);
        return end > start ? text.substring(start, end) : "(missing)";
    }

    private static long folderSize(File dir) {
        long total = 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        for (File f : files) {
            total += f.isDirectory() ? folderSize(f) : f.length();
            if (total > 4L * 1024 * 1024 * 1024) return total;
        }
        return total;
    }
}
