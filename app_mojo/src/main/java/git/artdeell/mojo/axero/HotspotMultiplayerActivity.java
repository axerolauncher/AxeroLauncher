package git.artdeell.mojo.axero;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Hotspot / LAN multiplayer helper.
 *
 * Minecraft itself provides the multiplayer: Java Edition singleplayer
 * "Open to LAN" (or a server jar the user runs), and Starling/Horizon LAN
 * play. This screen only finds this phone's local IP addresses, builds the
 * join address friends type in, and explains the host steps. It does not
 * run a server by itself.
 */
public class HotspotMultiplayerActivity extends Activity {
    private TextView mAddresses;
    private String mJoinAddress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Hotspot Multiplayer (LAN)");
        title.setTextSize(22);
        root.addView(title);

        TextView guide = new TextView(this);
        guide.setText("Host (this phone):\n"
                + "1. Turn ON your phone hotspot. Friends join your hotspot Wi-Fi first.\n"
                + "2. Download the game/version BEFORE, while you still have internet.\n"
                + "3. Java Edition: open your world, Pause > Open to LAN > Start LAN World. "
                + "Minecraft shows a port number in chat; friends use IP:that-port.\n"
                + "   A dedicated server jar uses port 25565 by default.\n"
                + "4. Rust Edition (Starling): host/open the world for LAN inside Starling; "
                + "friends on the same hotspot join from their multiplayer/LAN list, or by IP if asked.\n\n"
                + "Friends:\n"
                + "- Same edition and same Minecraft version as the host (Java with Java, "
                + "Rust/Starling with Rust/Starling). Bedrock cannot join Java LAN.\n"
                + "- Multiplayer > Direct Connection, type the join address below.\n"
                + "- Online-mode/auth: everyone should sign in with their own account that "
                + "owns the game; offline names only work where the host allows them.\n\n"
                + "Low-end host warning: the host phone runs the game AND the world for "
                + "everyone. Expect heat, battery drain, and lag with many players or "
                + "heavy mods. Keep the host plugged in, lower render distance, and "
                + "prefer 2-4 players on a weak phone.");
        root.addView(guide);

        mAddresses = new TextView(this);
        mAddresses.setPadding(0, pad, 0, pad);
        root.addView(mAddresses);

        Button refresh = new Button(this);
        refresh.setText("Refresh my hotspot IP");
        refresh.setOnClickListener(v -> refreshAddresses());
        root.addView(refresh);

        Button copy = new Button(this);
        copy.setText("Copy join address (IP:25565)");
        copy.setOnClickListener(v -> {
            if (mJoinAddress == null) {
                Toast.makeText(this, "No local IP found yet. Turn on hotspot/Wi-Fi first.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("AxeroLauncher join address", mJoinAddress));
            Toast.makeText(this, "Copied: " + mJoinAddress, Toast.LENGTH_SHORT).show();
        });
        root.addView(copy);

        Button share = new Button(this);
        share.setText("Share join address");
        share.setOnClickListener(v -> {
            if (mJoinAddress == null) {
                Toast.makeText(this, "No local IP found yet.", Toast.LENGTH_LONG).show();
                return;
            }
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT,
                    "Join my Minecraft hotspot world: " + mJoinAddress
                            + " (join my hotspot Wi-Fi first, same version/edition)");
            startActivity(Intent.createChooser(intent, "Share join address"));
        });
        root.addView(share);

        Button hotspotSettings = new Button(this);
        hotspotSettings.setText("Open hotspot / wireless settings");
        hotspotSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
        root.addView(hotspotSettings);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        refreshAddresses();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAddresses();
    }

    private void refreshAddresses() {
        List<String> found = localIpv4Addresses();
        if (found.isEmpty()) {
            mJoinAddress = null;
            mAddresses.setText("No local IP found. Turn ON hotspot (host) or join Wi-Fi, then refresh.");
            return;
        }
        StringBuilder sb = new StringBuilder("This phone's local IP(s):\n");
        for (String ip : found) sb.append("• ").append(ip).append('\n');
        mJoinAddress = found.get(0) + ":25565";
        sb.append("\nJoin address (dedicated server / default port): ").append(mJoinAddress)
          .append("\nFor Open to LAN, replace 25565 with the port Minecraft shows in chat.");
        mAddresses.setText(sb.toString());
    }

    /** Hotspot interfaces first (ap/wlan), then other private IPv4 addresses. */
    static List<String> localIpv4Addresses() {
        List<String> hotspot = new ArrayList<>();
        List<String> others = new ArrayList<>();
        try {
            for (NetworkInterface iface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!iface.isUp() || iface.isLoopback()) continue;
                String name = iface.getName().toLowerCase();
                for (InetAddress addr : Collections.list(iface.getInetAddresses())) {
                    if (!(addr instanceof Inet4Address) || addr.isLoopbackAddress()) continue;
                    String ip = addr.getHostAddress();
                    if (name.startsWith("ap") || name.contains("wlan") || name.contains("softap")) {
                        hotspot.add(ip);
                    } else if (addr.isSiteLocalAddress()) {
                        others.add(ip);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        hotspot.addAll(others);
        return hotspot;
    }
}
