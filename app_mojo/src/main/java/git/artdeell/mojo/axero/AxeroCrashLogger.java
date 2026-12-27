package git.artdeell.mojo.axero;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Writes crash stack traces where Stephen can find/send them. */
public final class AxeroCrashLogger {
    private static boolean installed;

    private AxeroCrashLogger() {}

    public static synchronized void install(final Context context) {
        if (installed) return;
        installed = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try { write(app, throwable); } catch (Throwable ignored) {}
            if (previous != null) previous.uncaughtException(thread, throwable);
        });
    }

    public static File write(Context context, Throwable throwable) {
        String body = "AxeroLauncher crash report\n"
                + "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "ABIs: " + java.util.Arrays.toString(Build.SUPPORTED_ABIS) + "\n\n"
                + Log.getStackTraceString(throwable) + "\n";
        File[] dirs = {
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                context.getExternalFilesDir(null),
                context.getFilesDir()
        };
        File written = null;
        for (File dir : dirs) {
            if (dir == null) continue;
            try {
                if (!dir.exists()) dir.mkdirs();
                File file = new File(dir, "AxeroCrash.txt");
                try (PrintWriter out = new PrintWriter(new FileWriter(file, true))) {
                    out.println(body);
                }
                written = file;
            } catch (Throwable ignored) {}
        }
        return written;
    }

    public static String readLatest(Context context) {
        File[] files = {
                new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "AxeroCrash.txt"),
                new File(context.getFilesDir(), "AxeroCrash.txt")
        };
        for (File file : files) {
            try {
                if (file.exists() && file.length() > 0) {
                    byte[] data = new byte[(int) Math.min(file.length(), 12000)];
                    try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
                        int n = in.read(data);
                        if (n > 0) return new String(data, 0, n, "UTF-8");
                    }
                }
            } catch (Throwable ignored) {}
        }
        return "Walang crash log pa.";
    }
}
