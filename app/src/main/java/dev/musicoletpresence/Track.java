package dev.musicoletpresence;

import android.content.Intent;

import java.util.Objects;

/**
 * What is playing. startMs/endMs are Unix epoch milliseconds, 0 if unknown.
 * cover is a public image URL, or empty.
 */
record Track(String title, String artist, String album, long startMs, long endMs, boolean playing, String cover) {

    static final Track STOPPED = new Track("", "", "", 0, 0, false, "");

    Track withCover(String url) {
        return new Track(title, artist, album, startMs, endMs, playing, url);
    }

    boolean sameSong(Track o) {
        return o != null && playing && o.playing
                && title.equals(o.title) && artist.equals(o.artist) && album.equals(o.album);
    }

    /** True if Discord should be updated when going from {@code old} to this. */
    boolean differsFrom(Track old) {
        if (old == null || playing != old.playing) return true;
        if (!playing) return false;
        return !sameSong(old)
                || !cover.equals(old.cover)
                || Math.abs(startMs - old.startMs) > 2000;
    }

    static Track fromIntent(Intent i) {
        if (!i.getBooleanExtra("playing", false)) return STOPPED;
        return new Track(
                extra(i, "title"),
                extra(i, "artist"),
                extra(i, "album"),
                i.getLongExtra("start", 0),
                i.getLongExtra("end", 0),
                true,
                extra(i, "cover"));
    }

    private static String extra(Intent i, String key) {
        return Objects.toString(i.getStringExtra(key), "");
    }
}
