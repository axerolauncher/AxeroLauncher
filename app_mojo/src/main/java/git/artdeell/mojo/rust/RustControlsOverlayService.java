package git.artdeell.mojo.rust;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import git.artdeell.mojo.Tools;

/**
 * MojoLauncher custom controls over the Rust game.
 *
 * Reads the selected MojoLauncher control layout (same controlmap/*.json
 * format, importable from MojoLauncher) and draws its buttons as an
 * overlay while Rust Mode plays. Buttons send the layout's keycodes as
 * Android key events injected into Axero's own process, which is where
 * the embedded Rust game activity runs. The Rust engine also has its own
 * built-in touch controls; this overlay is for players who want their
 * Mojo layout on top, and can be turned off in Rust settings.
 */
public class RustControlsOverlayService extends Service {
    private WindowManager mWindowManager;
    private FrameLayout mRoot;

    // Mojo/Pojav keycodes are GLFW key codes; map the common ones to Android.
    private static final Map<Integer, Integer> GLFW_TO_ANDROID = new HashMap<>();
    static {
        GLFW_TO_ANDROID.put(87, KeyEvent.KEYCODE_W);
        GLFW_TO_ANDROID.put(65, KeyEvent.KEYCODE_A);
        GLFW_TO_ANDROID.put(83, KeyEvent.KEYCODE_S);
        GLFW_TO_ANDROID.put(68, KeyEvent.KEYCODE_D);
        GLFW_TO_ANDROID.put(32, KeyEvent.KEYCODE_SPACE);
        GLFW_TO_ANDROID.put(340, KeyEvent.KEYCODE_SHIFT_LEFT);
        GLFW_TO_ANDROID.put(341, KeyEvent.KEYCODE_CTRL_LEFT);
        GLFW_TO_ANDROID.put(69, KeyEvent.KEYCODE_E);
        GLFW_TO_ANDROID.put(81, KeyEvent.KEYCODE_Q);
        GLFW_TO_ANDROID.put(70, KeyEvent.KEYCODE_F);
        GLFW_TO_ANDROID.put(82, KeyEvent.KEYCODE_R);
        GLFW_TO_ANDROID.put(84, KeyEvent.KEYCODE_T);
        GLFW_TO_ANDROID.put(256, KeyEvent.KEYCODE_ESCAPE);
        GLFW_TO_ANDROID.put(49, KeyEvent.KEYCODE_1);
        GLFW_TO_ANDROID.put(50, KeyEvent.KEYCODE_2);
        GLFW_TO_ANDROID.put(51, KeyEvent.KEYCODE_3);
        GLFW_TO_ANDROID.put(52, KeyEvent.KEYCODE_4);
        GLFW_TO_ANDROID.put(53, KeyEvent.KEYCODE_5);
        GLFW_TO_ANDROID.put(54, KeyEvent.KEYCODE_6);
        GLFW_TO_ANDROID.put(55, KeyEvent.KEYCODE_7);
        GLFW_TO_ANDROID.put(56, KeyEvent.KEYCODE_8);
        GLFW_TO_ANDROID.put(57, KeyEvent.KEYCODE_9);
    }

    public static boolean canDraw(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || Settings.canDrawOverlays(context);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (mRoot == null) showOverlay();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (mRoot != null && mWindowManager != null) {
            try { mWindowManager.removeView(mRoot); } catch (Exception ignored) {}
            mRoot = null;
        }
        super.onDestroy();
    }

    private void showOverlay() {
        mWindowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int screenW = Math.max(metrics.widthPixels, metrics.heightPixels);
        int screenH = Math.min(metrics.widthPixels, metrics.heightPixels);

        mRoot = new FrameLayout(this);
        // Touches pass through except on the buttons themselves.
        mRoot.setOnTouchListener((v, event) -> false);

        try {
            String layoutName = AxeroMode.rustControlsLayout(this);
            File file = new File(Tools.CTRLMAP_PATH, layoutName + ".json");
            if (!file.isFile()) file = new File(Tools.CTRLDEF_FILE);
            JSONObject root = new JSONObject(readFile(file));
            JSONArray buttons = root.optJSONArray("mControlDataList");
            if (buttons != null) {
                for (int i = 0; i < buttons.length(); i++) {
                    JSONObject data = buttons.optJSONObject(i);
                    if (data == null || !data.optBoolean("displayInGame", true)) continue;
                    addButton(data, screenW, screenH, metrics.density);
                }
            }
        } catch (Exception e) {
            // No readable layout: overlay stays empty, engine touch controls still work.
        }

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        mWindowManager.addView(mRoot, params);
    }

    private void addButton(JSONObject data, int screenW, int screenH, float density) {
        String name = data.optString("name", "");
        JSONArray keycodes = data.optJSONArray("keycodes");
        float widthDp = (float) data.optDouble("width", 56);
        float heightDp = (float) data.optDouble("height", 56);
        if (widthDp <= 0) widthDp = 56;
        if (heightDp <= 0) heightDp = 56;
        int x = (int) evalDynamic(data.optString("dynamicX", ""), screenW, screenH);
        int y = (int) evalDynamic(data.optString("dynamicY", ""), screenW, screenH);

        Button button = new Button(this);
        button.setText(name);
        button.setTextColor(Color.WHITE);
        button.setBackgroundColor(Color.argb(90, 0, 0, 0));
        float opacity = (float) data.optDouble("opacity", 0.7);
        button.setAlpha(Math.max(0.15f, Math.min(1f, opacity)));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                (int) (widthDp * density), (int) (heightDp * density));
        lp.leftMargin = Math.max(0, Math.min(x, screenW - lp.width));
        lp.topMargin = Math.max(0, Math.min(y, screenH - lp.height));
        button.setLayoutParams(lp);

        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                sendKeys(keycodes, KeyEvent.ACTION_DOWN);
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                sendKeys(keycodes, KeyEvent.ACTION_UP);
                return true;
            }
            return false;
        });
        mRoot.addView(button);
    }

    private void sendKeys(JSONArray keycodes, int action) {
        if (keycodes == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        for (int i = 0; i < keycodes.length(); i++) {
            int glfw = keycodes.optInt(i, 0);
            Integer android = GLFW_TO_ANDROID.get(glfw);
            if (android == null) continue;
            KeyEvent event = new KeyEvent(now, now, action, android, 0);
            // Inject into Axero's own process, where the Rust game activity runs.
            new Thread(() -> {
                try {
                    new android.app.Instrumentation().sendKeySync(event);
                } catch (Exception ignored) {}
            }).start();
        }
    }

    /** Mojo dynamic positions look like "0.5 * ${screen_width} - 100". */
    private static double evalDynamic(String expr, int screenW, int screenH) {
        if (expr == null || expr.isEmpty()) return 0;
        try {
            String cleaned = expr
                    .replace("${screen_width}", String.valueOf(screenW))
                    .replace("${screen_height}", String.valueOf(screenH))
                    .replaceAll("[^0-9.+\\-*/() ]", "");
            return eval(cleaned);
        } catch (Exception e) {
            return 0;
        }
    }

    private static double eval(String expr) {
        // Tiny +/-/*// evaluator for the cleaned dynamic-position expression.
        expr = expr.trim();
        int depth = 0;
        for (int i = expr.length() - 1; i >= 0; i--) {
            char c = expr.charAt(i);
            if (c == ')') depth++;
            else if (c == '(') depth--;
            else if (depth == 0 && (c == '+' || c == '-') && i > 0) {
                double left = eval(expr.substring(0, i));
                double right = eval(expr.substring(i + 1));
                return c == '+' ? left + right : left - right;
            }
        }
        depth = 0;
        for (int i = expr.length() - 1; i >= 0; i--) {
            char c = expr.charAt(i);
            if (c == ')') depth++;
            else if (c == '(') depth--;
            else if (depth == 0 && (c == '*' || c == '/')) {
                double left = eval(expr.substring(0, i));
                double right = eval(expr.substring(i + 1));
                return c == '*' ? left * right : left / right;
            }
        }
        expr = expr.replace("(", "").replace(")", "").trim();
        return expr.isEmpty() ? 0 : Double.parseDouble(expr);
    }

    private static String readFile(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int read = 0;
            while (read < bytes.length) {
                int n = in.read(bytes, read, bytes.length - read);
                if (n < 0) break;
                read += n;
            }
            return new String(bytes, 0, read, StandardCharsets.UTF_8);
        }
    }
}
