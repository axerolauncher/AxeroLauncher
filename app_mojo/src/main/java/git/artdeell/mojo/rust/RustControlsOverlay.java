package git.artdeell.mojo.rust;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import com.google.gson.Gson;

import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import git.artdeell.mojo.Tools;
import git.artdeell.mojo.input.ControlData;
import git.artdeell.mojo.input.CustomControls;

/**
 * Mojo custom controls inside the Rust game activity.
 *
 * Draws the selected MojoLauncher controlmap layout (the same
 * controlmap/*.json format imported from MojoLauncher) as an
 * in-activity touch layer over the game surface. This needs no
 * SYSTEM_ALERT_WINDOW overlay permission, which Android Go blocks.
 * Button presses are sent to the activity as Android key events,
 * which is what the engine's GameActivity input path reads.
 * Only plain buttons are drawn; drawers and joysticks from the
 * layout are skipped, and the engine's own touch controls stay
 * available underneath where no Mojo button covers the screen.
 */
public final class RustControlsOverlay extends View {
    private static final String TAG = "AxeroRustControls";

    private final Activity activity;
    private final List<ControlData> buttons = new ArrayList<>();
    private final Map<Integer, ControlData> pressedByPointer = new HashMap<>();
    private final Map<ControlData, Boolean> toggleState = new HashMap<>();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

    public RustControlsOverlay(Activity activity) {
        super(activity);
        this.activity = activity;
        setWillNotDraw(false);
        stroke.setStyle(Paint.Style.STROKE);
        text.setColor(Color.WHITE);
        text.setTextAlign(Paint.Align.CENTER);
        loadLayout(activity);
    }

    private void loadLayout(Context context) {
        CustomControls layout = null;
        for (File file : candidateFiles(context)) {
            try {
                if (file != null && file.isFile()) {
                    try (FileReader reader = new FileReader(file)) {
                        layout = new Gson().fromJson(reader, CustomControls.class);
                    }
                    if (layout != null && layout.mControlDataList != null
                            && !layout.mControlDataList.isEmpty()) {
                        Log.i(TAG, "Mojo controls layout: " + file.getAbsolutePath());
                        break;
                    }
                    layout = null;
                }
            } catch (Throwable e) {
                Log.w(TAG, "Could not load controls layout " + file, e);
                layout = null;
            }
        }
        if (layout == null) {
            layout = new CustomControls(context);
            Log.i(TAG, "Mojo controls: built-in default layout");
        }
        for (ControlData data : layout.mControlDataList) {
            if (data != null && data.displayInGame && hasRealKey(data)) {
                buttons.add(data);
            }
        }
    }

    private List<File> candidateFiles(Context context) {
        List<File> files = new ArrayList<>();
        String name = AxeroMode.rustControlsLayout(context);
        if (name == null || name.trim().isEmpty()) name = "default";
        if (!name.endsWith(".json")) name = name + ".json";
        try {
            Tools.initStorageConstants(context);
            files.add(new File(Tools.CTRLMAP_PATH, name));
            files.add(new File(Tools.CTRLDEF_FILE));
        } catch (Throwable e) {
            Log.w(TAG, "Storage constants unavailable", e);
        }
        files.add(new File(context.getFilesDir(), "controlmap/" + name));
        files.add(new File(context.getFilesDir(), "controlmap/default.json"));
        File external = context.getExternalFilesDir(null);
        if (external != null) {
            files.add(new File(external, "controlmap/" + name));
            files.add(new File(external, "controlmap/default.json"));
        }
        return files;
    }

    private static boolean hasRealKey(ControlData data) {
        if (data.keycodes == null) return false;
        for (int keycode : data.keycodes) {
            if (keycode > 0) return true;
        }
        return false;
    }

    private RectF rectFor(ControlData data) {
        int w = getWidth();
        int h = getHeight();
        float width = Math.max(24f, data.getWidth());
        float height = Math.max(24f, data.getHeight());
        float x;
        float y;
        try {
            x = data.insertDynamicPos(data.dynamicX, w, h);
            y = data.insertDynamicPos(data.dynamicY, w, h);
        } catch (Throwable e) {
            x = 0;
            y = 0;
        }
        x = Math.max(0, Math.min(x, Math.max(0, w - width)));
        y = Math.max(0, Math.min(y, Math.max(0, h - height)));
        return new RectF(x, y, x + width, y + height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() == 0 || getHeight() == 0) return;
        float density = getResources().getDisplayMetrics().density;
        text.setTextSize(13f * density);
        for (ControlData data : buttons) {
            RectF rect = rectFor(data);
            boolean active = pressedByPointer.containsValue(data)
                    || Boolean.TRUE.equals(toggleState.get(data));
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(active ? 0x8032C864 : 0x4D000000);
            float radius = Math.min(rect.width(), rect.height()) * 0.25f;
            canvas.drawRoundRect(rect, radius, radius, fill);
            stroke.setColor(0xCCFFFFFF);
            stroke.setStrokeWidth(1.5f * density);
            canvas.drawRoundRect(rect, radius, radius, stroke);
            String label = data.name == null ? "" : data.name;
            Paint.FontMetrics fm = text.getFontMetrics();
            float baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(label, rect.centerX(), baseline, text);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int index = event.getActionIndex();
        int pointerId = event.getPointerId(index);
        float x = event.getX(index);
        float y = event.getY(index);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                ControlData hit = hitButton(x, y);
                if (hit == null) return false;
                pressedByPointer.put(pointerId, hit);
                if (hit.isToggle) {
                    boolean now = !Boolean.TRUE.equals(toggleState.get(hit));
                    toggleState.put(hit, now);
                    sendKeys(hit, now);
                } else {
                    sendKeys(hit, true);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL: {
                ControlData hit = pressedByPointer.remove(pointerId);
                if (hit == null) return false;
                if (!hit.isToggle && !pressedByPointer.containsValue(hit)) {
                    sendKeys(hit, false);
                }
                invalidate();
                return true;
            }
            default:
                return !pressedByPointer.isEmpty();
        }
    }

    private ControlData hitButton(float x, float y) {
        for (int i = buttons.size() - 1; i >= 0; i--) {
            if (rectFor(buttons.get(i)).contains(x, y)) return buttons.get(i);
        }
        return null;
    }

    private void sendKeys(ControlData data, boolean down) {
        if (data.keycodes == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        for (int keycode : data.keycodes) {
            if (keycode <= 0) continue;
            KeyEvent event = new KeyEvent(now, now,
                    down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP, keycode, 0);
            activity.dispatchKeyEvent(event);
        }
    }
}
