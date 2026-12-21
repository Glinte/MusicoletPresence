package dev.musicoletpresence;

import android.content.Intent;

import java.util.Objects;

/** What is playing. startMs/endMs are Unix epoch milliseconds, 0 if unknown. */
record Track(String title, String artist, String album, long startMs, long endMs, boolean playing) {

    static final Track STOPPED = new Track("", "", "", 0, 0, false);

    /** True if Discord should be updated when going from {@code old} to this. */
    boolean differsFrom(Track old) {
        if (old == null || playing != old.playing) return true;
        if (!playing) return false;
        return !Objects.equals(title, old.title)
                || !Objects.equals(artist, old.artist)
                || !Objects.equals(album, old.album)
                || Math.abs(startMs - old.startMs) > 2000;
    }

    static Track fromIntent(Intent i) {
        if (!i.getBooleanExtra("playing", false)) return STOPPED;
        return new Track(
                Objects.toString(i.getStringExtra("title"), ""),
                Objects.toString(i.getStringExtra("artist"), ""),
                Objects.toString(i.getStringExtra("album"), ""),
                i.getLongExtra("start", 0),
                i.getLongExtra("end", 0),
                true);
    }
}
