package git.artdeell.mojo.axero;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Tiny safe-mode entry screen. No Mojo/Rust/native dependencies are touched
 * here, so it opens even on low-RAM Android Go phones. The heavy launcher
 * only starts when Stephen taps a button.
 */
public class AxeroSafeActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AxeroCrashLogger.install(this);
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0A1F16);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);

        TextView title = text("AXERO Launcher", 30, Color.WHITE, true);
        root.addView(title);
        root.addView(text("Safe mode • " + Build.MANUFACTURER + " " + Build.MODEL
                + " • Android " + Build.VERSION.RELEASE, 15, 0xFFB7E4C7, false));

        root.addView(button("▶  Buksan ang AxeroLauncher", v -> open(
                "git.artdeell.mojo.TestStorageActivity")));
        root.addView(button("☕  Mojo Java Mode lang", v -> open(
                "git.artdeell.mojo.LauncherActivity")));
        root.addView(button("⚙  Tingnan ang crash log", v -> showLog(root)));
        root.addView(button("📤  I-share ang crash log", v -> shareLog()));

        TextView note = text("Kung mag-force stop, buksan ulit ito at pindutin "
                + "ang crash log, tapos i-send kay Muse ang nakasulat. "
                + "Naka-save din ito sa Downloads/AxeroCrash.txt.",
                14, 0xFFB7E4C7, false);
        root.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private void open(String className) {
        try {
            Intent intent = new Intent();
            intent.setClassName(this, className);
            startActivity(intent);
        } catch (Throwable t) {
            AxeroCrashLogger.write(this, t);
            Toast.makeText(this, "Hindi mabuksan: " + t, Toast.LENGTH_LONG).show();
        }
    }

    private void showLog(LinearLayout root) {
        TextView log = text(AxeroCrashLogger.readLatest(this), 12, Color.WHITE, false);
        log.setBackgroundColor(0xFF123324);
        log.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.addView(log);
    }

    private void shareLog() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "AxeroLauncher crash log");
        send.putExtra(Intent.EXTRA_TEXT, AxeroCrashLogger.readLatest(this));
        startActivity(Intent.createChooser(send, "I-share ang crash log"));
    }

    private Button button(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(19);
        b.setAllCaps(false);
        b.setTextColor(0xFF06231A);
        b.setBackgroundColor(0xFF4ADE80);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(64));
        lp.setMargins(0, dp(10), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
