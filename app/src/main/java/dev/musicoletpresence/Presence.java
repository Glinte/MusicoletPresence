package dev.musicoletpresence;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import com.discord.socialsdk.DiscordSocialSdkInit;

/**
 * Owns the Discord Social SDK client. Every SDK call runs on one thread.
 * Updates are held until {@link #attach(Context)} has run.
 */
final class Presence {
    private static final String TAG = "MusicoletPresence";
    private static final long PUMP_MS = 100;

    static {
        System.loadLibrary("presence");
    }

    private static final Handler handler;
    private static boolean attached;
    private static boolean ready;
    private static Track pending;

    static {
        HandlerThread thread = new HandlerThread("discord-sdk");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    private Presence() {}

    /** Call on the main thread. */
    static void attach(Context context) {
        if (attached) return;
        attached = true;
        DiscordSocialSdkInit.setEngineActivity(new ContextActivity(context));
        handler.post(() -> {
            if (BuildConfig.DISCORD_APP_ID == 0) {
                Log.e(TAG, "Built without -PdiscordAppId");
                return;
            }
            nativeInit(BuildConfig.DISCORD_APP_ID);
            ready = true;
            pump();
            if (pending != null) apply(pending);
        });
    }

    static void set(Track track) {
        handler.post(() -> {
            pending = track;
            if (ready) apply(track);
        });
    }

    private static void apply(Track t) {
        if (t.playing()) nativeUpdate(t.title(), t.artist(), t.album(), t.cover(), t.startMs(), t.endMs());
        else nativeClear();
    }

    private static void pump() {
        nativeRunCallbacks();
        handler.postDelayed(Presence::pump, PUMP_MS);
    }

    private static native void nativeInit(long appId);

    private static native void nativeUpdate(String title, String artist, String album, String cover,
                                            long startMs, long endMs);

    private static native void nativeClear();

    private static native void nativeRunCallbacks();
}
