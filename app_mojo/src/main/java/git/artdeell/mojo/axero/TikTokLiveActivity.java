package git.artdeell.mojo.axero;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * TikTok LIVE helper.
 *
 * Honest scope: AxeroLauncher does not yet encode/send RTMP video itself
 * (that needs a MediaProjection + H.264/AAC + RTMP encoder stack, heavy on
 * a low-end phone). This screen gives the real routes that work today:
 * go LIVE in the TikTok app, or use TikTok LIVE Studio / OBS with a stream
 * key on a PC. It also prepares the background pieces for a future encoder:
 * screen-capture permission check and a foreground service with a
 * persistent notification so a session is not dropped when switching apps.
 */
public class TikTokLiveActivity extends Activity {
    private static final int REQUEST_CAPTURE = 7001;
    private TextView mStatus;
    private EditText mServerUrl;
    private EditText mStreamKey;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("TikTok LIVE");
        title.setTextSize(22);
        root.addView(title);

        TextView guide = new TextView(this);
        guide.setText("Eligibility (TikTok's rules, they vary by region and can change): "
                + "usually 18+ and about 1,000 followers, account in good standing, "
                + "LIVE available in your region. A stream key (for OBS/encoders) is a "
                + "separate permission from TikTok LIVE Studio / LIVE Center and is not "
                + "available to every account.\n\n"
                + "Ways to go LIVE today:\n"
                + "1. Phone: open TikTok > + > LIVE. This is the lightest route for a "
                + "low-end phone; use a second phone/camera pointed at gameplay, or "
                + "TikTok's mobile gaming LIVE if your account has it.\n"
                + "2. PC: TikTok LIVE Studio (no key needed) or OBS + Server URL/Stream Key "
                + "from LIVE Center. Recommended encoder: H.264 + AAC, 720x1280 or "
                + "1080x1920, 30 fps, about 4,000-6,000 kbps.\n\n"
                + "Background: start the keep-alive session below before switching apps. "
                + "It runs as a foreground service with a persistent notification, so "
                + "Android is far less likely to stop it. It is not a guarantee: a "
                + "low-end phone can still kill the game or the stream for RAM/battery, "
                + "Minecraft may pause when it is not on screen, and screen capture "
                + "shows whatever is on your screen (notifications included). "
                + "Allow battery-optimization exemption for AxeroLauncher and keep the "
                + "phone plugged in. Picture-in-picture for the game is not implemented.\n\n"
                + "Warnings: streaming uses lots of data, battery, and heat. Do not play "
                + "copyrighted music on LIVE. Never share your stream key: anyone with "
                + "it can stream to your account. The key field below is never saved, "
                + "logged, or sent anywhere by AxeroLauncher.");
        root.addView(guide);

        mStatus = new TextView(this);
        mStatus.setPadding(0, pad, 0, pad);
        root.addView(mStatus);

        Button openTikTok = new Button(this);
        openTikTok.setText("Open TikTok app (go LIVE there)");
        openTikTok.setOnClickListener(v -> openTikTok());
        root.addView(openTikTok);

        Button liveCenter = new Button(this);
        liveCenter.setText("Open TikTok LIVE Center (stream key, if eligible)");
        liveCenter.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://livecenter.tiktok.com/producer"))));
        root.addView(liveCenter);

        mServerUrl = new EditText(this);
        mServerUrl.setHint("RTMP Server URL from TikTok (rtmp://…)");
        mServerUrl.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        root.addView(mServerUrl);

        mStreamKey = new EditText(this);
        mStreamKey.setHint("Stream key (secret, not saved)");
        mStreamKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(mStreamKey);

        Button validate = new Button(this);
        validate.setText("Check RTMP settings (does not stream yet)");
        validate.setOnClickListener(v -> validateRtmp());
        root.addView(validate);

        Button capture = new Button(this);
        capture.setText("Check screen-capture permission");
        capture.setOnClickListener(v -> requestCapture());
        root.addView(capture);

        Button startService = new Button(this);
        startService.setText("Start background keep-alive session");
        startService.setOnClickListener(v -> {
            Intent intent = new Intent(this, AxeroStreamService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent);
            else startService(intent);
            mStatus.setText("Keep-alive session running. Check the persistent notification, "
                    + "then switch apps; it should stay. Stop it when you finish.");
        });
        root.addView(startService);

        Button stopService = new Button(this);
        stopService.setText("Stop background session");
        stopService.setOnClickListener(v -> {
            stopService(new Intent(this, AxeroStreamService.class));
            mStatus.setText("Background session stopped.");
        });
        root.addView(stopService);

        Button battery = new Button(this);
        battery.setText("Battery settings (allow background running)");
        battery.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });
        root.addView(battery);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    private void openTikTok() {
        String[] packages = {"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"};
        for (String pkg : packages) {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) {
                startActivity(intent);
                return;
            }
        }
        Toast.makeText(this, "TikTok app not found, opening tiktok.com", Toast.LENGTH_LONG).show();
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tiktok.com/")));
    }

    private void validateRtmp() {
        String url = mServerUrl.getText().toString().trim();
        boolean hasKey = mStreamKey.getText().length() >= 8;
        if (!url.startsWith("rtmp://") && !url.startsWith("rtmps://")) {
            mStatus.setText("Server URL must start with rtmp:// or rtmps:// (copy it from TikTok).");
        } else if (!hasKey) {
            mStatus.setText("Paste your stream key from TikTok LIVE Center. Keep it secret.");
        } else {
            mStatus.setText("RTMP settings look complete. AxeroLauncher cannot send the "
                    + "stream yet: use these in OBS/TikTok LIVE Studio on a PC today. "
                    + "Your key was not saved or sent anywhere.");
        }
    }

    private void requestCapture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            mStatus.setText("Screen capture needs Android 5.0+.");
            return;
        }
        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CAPTURE) return;
        mStatus.setText(resultCode == RESULT_OK
                ? "Screen-capture permission granted. A future encoder can use this; "
                        + "remember capture shows everything on screen."
                : "Screen-capture permission denied. LIVE screen sharing cannot work without it.");
    }
}
