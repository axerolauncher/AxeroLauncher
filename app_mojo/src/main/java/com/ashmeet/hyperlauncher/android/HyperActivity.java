package com.ashmeet.hyperlauncher.android;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.system.Os;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.annotation.Keep;

import java.io.File;

/**
 * Direct-launch host activity for the Horizon Rust engine
 * (libhorizon_android.so) inside AxeroLauncher.
 *
 * The class name and package intentionally match Hyper Launcher v3
 * (https://github.com/ashmeet-op/Hyper_Launcher_v3, LGPL-3.0) because
 * the native engine looks up its host activity callbacks by that name.
 * This is a small Java adaptation written for Axero: it applies the
 * engine environment, loads the native library before the GameActivity
 * starts, and answers the callbacks the engine may call. Touch input
 * uses the engine's own built-in controls; Axero adds no overlay.
 * AxeroLauncher is a fork of MojoLauncher (LGPL-3.0).
 */
@Keep
public class HyperActivity extends com.google.androidgamesdk.GameActivity {
    private static final String TAG = "HyperActivity";

    public static final String EXTRA_ENGINE_HOME = "dev.horizon.android.extra.ENGINE_HOME";
    public static final String EXTRA_GAME_DIR = "dev.horizon.android.extra.GAME_DIR";
    public static final String EXTRA_QUICK_PLAY_WORLD = "dev.horizon.android.extra.QUICK_PLAY_WORLD";
    public static final String EXTRA_QUICK_PLAY_SERVER = "dev.horizon.android.extra.QUICK_PLAY_SERVER";
    public static final String EXTRA_RENDERER = "dev.horizon.android.extra.RENDERER";
    public static final String EXTRA_ACCOUNT_NAME = "dev.horizon.android.extra.ACCOUNT_NAME";
    public static final String EXTRA_ACCOUNT_UUID = "dev.horizon.android.extra.ACCOUNT_UUID";
    public static final String EXTRA_ACCOUNT_TOKEN = "dev.horizon.android.extra.ACCOUNT_TOKEN";
    public static final String EXTRA_ACCOUNT_TYPE = "dev.horizon.android.extra.ACCOUNT_TYPE";
    public static final String EXTRA_SKIN_PATH = "dev.horizon.android.extra.SKIN_PATH";
    public static final String EXTRA_CAPE_PATH = "dev.horizon.android.extra.CAPE_PATH";

    public static volatile boolean isActivityActive;
    public static volatile int mImeHeight;
    public static volatile int mForcedPanningHeight;

    private volatile boolean pointerWanted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        try {
            HorizonEnvironment.apply(this, getIntent());
            loadGame(this);
        } catch (Throwable t) {
            Log.e(TAG, "Game startup failed", t);
            Toast.makeText(getApplicationContext(),
                    "Could not start the Rust game: " + t.getMessage(),
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        try {
            onStorage(sharedFolder(this));
        } catch (Throwable ignored) {}

        super.onCreate(savedInstanceState);
        // Mojo custom controls as an in-activity touch layer over the
        // game surface. No overlay permission is needed for this.
        try {
            addContentView(
                    new git.artdeell.mojo.rust.RustControlsOverlay(this),
                    new android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable e) {
            Log.w(TAG, "Mojo controls overlay unavailable", e);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }
        hideSystemUi();
    }

    @SuppressLint("UnsafeDynamicallyLoadedCode")
    public static void loadGame(Context context) {
        try {
            Os.setenv("RUST_MIN_STACK",
                    Process.is64Bit() ? "16777216" : "8388608", false);
        } catch (Throwable ignored) {}
        System.loadLibrary("horizon_android");
        Log.i(TAG, "Loaded libhorizon_android.so");
    }

    public static String sharedFolder(Context context) {
        boolean allowed;
        if (Build.VERSION.SDK_INT >= 30) {
            allowed = android.os.Environment.isExternalStorageManager();
        } else {
            allowed = context.checkSelfPermission(
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return allowed
                ? new File(android.os.Environment.getExternalStorageDirectory(),
                        "Starling").getPath()
                : null;
    }

    private void hideSystemUi() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                getWindow().setDecorFitsSystemWindows(false);
                WindowInsetsController controller =
                        getWindow().getInsetsController();
                if (controller != null) {
                    controller.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.systemBars());
                }
            } else {
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }
        } catch (Throwable e) {
            Log.w(TAG, "Could not hide system UI", e);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        isActivityActive = true;
        hideSystemUi();
    }

    @Override
    protected void onPause() {
        isActivityActive = false;
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            nativeDocumentResult(requestCode, resultCode,
                    data == null ? null : data.getDataString());
        } catch (Throwable e) {
            Log.w(TAG, "nativeDocumentResult failed", e);
        }
    }

    @Override
    public void onPointerCaptureChanged(boolean hasCapture) {
        super.onPointerCaptureChanged(hasCapture);
        onGrabStateChanged(hasCapture);
        if (!hasCapture && pointerWanted) {
            pointerWanted = false;
            try {
                onPointerCaptureLost();
            } catch (Throwable ignored) {}
        }
    }

    // Callbacks the native engine may call on this activity.

    @Keep
    public String versionName() {
        try {
            String version = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            return version == null ? "0.9.0" : version;
        } catch (Throwable ignored) {
            return "0.9.0";
        }
    }

    @Keep
    public boolean releaseBuild() {
        return false;
    }

    @Keep
    public void setDisplayPreferences(int width, int height, int refreshRate,
                                      int renderQuality, int colorSpace) {
        Log.i(TAG, "setDisplayPreferences " + width + "x" + height
                + " @" + refreshRate);
    }

    @Keep
    public void firstFrame() {
        Log.i(TAG, "firstFrame");
    }

    @Keep
    public void showTextMirror(String text, int cursor, int anchor,
                               int maxLength, int flags, int generation) {
        Log.i(TAG, "showTextMirror generation=" + generation);
    }

    @Keep
    public void updateTextMirror(String text, int cursor, int anchor,
                                 int maxLength, int flags, int generation) {
    }

    @Keep
    public void hideTextMirror() {
    }

    @Keep
    public void onGrabStateChanged(boolean grabbing) {
        Log.i(TAG, "game grab=" + grabbing);
    }

    @Keep
    public void capturePointer(boolean capture) {
        runOnUiThread(() -> {
            pointerWanted = capture;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                View decor = getWindow().getDecorView();
                if (capture) decor.requestPointerCapture();
                else decor.releasePointerCapture();
            }
            onGrabStateChanged(capture);
        });
    }

    @Keep
    @SuppressLint("MissingPermission")
    public void vibrate(int milliseconds) {
        if (milliseconds <= 0) return;
        try {
            Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(milliseconds,
                        VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                //noinspection deprecation
                vibrator.vibrate(milliseconds);
            }
        } catch (Throwable ignored) {}
    }

    @Keep
    public boolean horizonAndroidInstalled() {
        return false;
    }

    @Keep
    public void quit() {
        Log.i(TAG, "Engine finished; closing game");
        runOnUiThread(() -> {
            try {
                finishAndRemoveTask();
            } catch (Throwable ignored) {
                finish();
            }
        });
    }

    @Keep
    public void reportCutout(int left, int top, int right, int bottom) {
        try {
            onSafeInsets(left, top, right, bottom);
        } catch (Throwable ignored) {}
    }

    @Keep
    public boolean onCapturedPointerEvent(MotionEvent event) {
        return false;
    }

    @Keep
    public static void switchKeyboardState(boolean panning) {
        mForcedPanningHeight = panning ? -1 : 0;
    }

    @Keep
    public static void toggleMouse(Context context) {
        Log.i(TAG, "toggleMouse requested; engine touch controls stay in charge");
    }

    // Native methods implemented by libhorizon_android.so.

    @Keep
    public native void nativeDocumentResult(int requestCode, int resultCode,
                                            String data);

    @Keep
    public native void onImeHeight(int pixels);

    public native void onSafeInsets(int left, int top, int right, int bottom);

    public native void onStorage(String folder);

    @Keep
    public native void onPointerCaptureLost();
}
