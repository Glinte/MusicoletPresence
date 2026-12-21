package dev.musicoletpresence;

import android.content.ComponentName;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;

import java.util.List;
import java.util.Objects;

/** Watches the player's media session. Notification access is only needed to call getActiveSessions. */
public final class MediaListener extends NotificationListenerService {
    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaSessionManager sessions;
    private MediaController controller;
    // Starts as STOPPED so a profile without the player never relays a clear.
    private Track last = Track.STOPPED;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = this::onSessions;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            publish();
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            publish();
        }

        @Override
        public void onSessionDestroyed() {
            watch(null);
        }
    };

    @Override
    public void onListenerConnected() {
        Presence.attach(this);
        sessions = getSystemService(MediaSessionManager.class);
        ComponentName me = new ComponentName(this, MediaListener.class);
        sessions.addOnActiveSessionsChangedListener(sessionsChanged, me);
        onSessions(sessions.getActiveSessions(me));
    }

    @Override
    public void onListenerDisconnected() {
        if (sessions != null) sessions.removeOnActiveSessionsChangedListener(sessionsChanged);
        watch(null);
    }

    private void onSessions(List<MediaController> active) {
        MediaController found = null;
        if (active != null) {
            for (MediaController c : active) {
                if (BuildConfig.PLAYER_PACKAGE.equals(c.getPackageName())) {
                    found = c;
                    break;
                }
            }
        }
        if (controller != null && found != null
                && controller.getSessionToken().equals(found.getSessionToken())) return;
        watch(found);
    }

    private void watch(MediaController c) {
        if (controller != null) controller.unregisterCallback(callback);
        controller = c;
        if (c != null) c.registerCallback(callback);
        publish();
    }

    private void publish() {
        Track t = read(controller);
        if (!t.playing()) {
            send(t);
            return;
        }
        String cover = Covers.cached(t);
        if (cover != null) {
            send(t.withCover(cover));
        } else {
            send(t);
            Covers.lookup(t, url -> main.post(() -> onCover(t, url)));
        }
    }

    private void onCover(Track looked, String url) {
        if (url.isEmpty() || !looked.sameSong(last)) return;
        send(last.withCover(url));
    }

    private void send(Track t) {
        if (!t.differsFrom(last)) return;
        last = t;
        Presence.set(t);
        Relay.send(this, t);
    }

    private static Track read(MediaController c) {
        if (c == null) return Track.STOPPED;
        PlaybackState s = c.getPlaybackState();
        MediaMetadata m = c.getMetadata();
        if (s == null || m == null || s.getState() != PlaybackState.STATE_PLAYING) return Track.STOPPED;

        long pos = s.getPosition();
        if (s.getLastPositionUpdateTime() > 0) {
            pos += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
        }
        long duration = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        long start = System.currentTimeMillis() - Math.max(pos, 0);
        long end = duration > 0 ? start + duration : 0;

        return new Track(
                text(m, MediaMetadata.METADATA_KEY_TITLE),
                text(m, MediaMetadata.METADATA_KEY_ARTIST),
                text(m, MediaMetadata.METADATA_KEY_ALBUM),
                start, end, true, "");
    }

    private static String text(MediaMetadata m, String key) {
        return Objects.toString(m.getString(key), "");
    }
}
