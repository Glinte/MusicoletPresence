package dev.musicoletpresence;

import android.content.Context;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Forwards tracks to this app's copy in the user's other profiles, via su + am. */
final class Relay {
    private static final String TAG = "MusicoletPresence";
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Pattern USER_ID = Pattern.compile("\\d+");

    private Relay() {}

    static void send(Context context, Track t) {
        List<Integer> users = otherProfiles(context);
        if (users.isEmpty()) return;
        String component = context.getPackageName() + "/" + RelayService.class.getName();
        executor.execute(() -> {
            for (int user : users) run(command(user, component, t));
        });
    }

    private static List<Integer> otherProfiles(Context context) {
        List<Integer> ids = new ArrayList<>();
        UserHandle me = Process.myUserHandle();
        for (UserHandle h : context.getSystemService(UserManager.class).getUserProfiles()) {
            if (h.equals(me)) continue;
            // UserHandle.getIdentifier() is hidden; toString() is "UserHandle{<id>}".
            Matcher m = USER_ID.matcher(h.toString());
            if (m.find()) ids.add(Integer.parseInt(m.group()));
        }
        return ids;
    }

    private static String command(int user, String component, Track t) {
        StringBuilder sb = new StringBuilder("am start-foreground-service --user ").append(user)
                .append(" -f 0x20 -n ").append(component)
                .append(" --ez playing ").append(t.playing());
        if (t.playing()) {
            sb.append(" --es title ").append(quote(t.title()))
                    .append(" --es artist ").append(quote(t.artist()))
                    .append(" --es album ").append(quote(t.album()))
                    .append(" --es cover ").append(quote(t.cover()))
                    .append(" --el start ").append(t.startMs())
                    .append(" --el end ").append(t.endMs());
        }
        return sb.toString();
    }

    private static String quote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private static void run(String cmd) {
        try {
            java.lang.Process p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes());
            if (p.waitFor() != 0) Log.w(TAG, "relay failed: " + out.trim());
        } catch (Exception e) {
            Log.w(TAG, "relay failed", e);
        }
    }
}
