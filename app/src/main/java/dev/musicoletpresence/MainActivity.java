package dev.musicoletpresence;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Status and a shortcut to notification access. */
public final class MainActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        status = new TextView(this);
        root.addView(status);

        Button access = new Button(this);
        access.setText("Notification access");
        access.setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        root.addView(access);

        setContentView(root);

    }

    @Override
    protected void onResume() {
        super.onResume();
        status.setText("Discord app ID: " + BuildConfig.DISCORD_APP_ID
                + "\nNotification access: " + (hasAccess() ? "yes" : "no (not needed in the work profile)"));
    }

    private boolean hasAccess() {
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        ComponentName me = new ComponentName(this, MediaListener.class);
        return enabled != null && enabled.contains(me.flattenToString());
    }
}
