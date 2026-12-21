package dev.musicoletpresence;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Finds a public cover URL for a track: iTunes Search first, then MusicBrainz +
 * Cover Art Archive. Discord needs a URL, and Musicolet only has a bitmap.
 * Only accepts results whose title and artist match, to avoid wrong covers.
 */
final class Covers {
    private static final String TAG = "MusicoletPresence";
    private static final String UA = "MusicoletPresence/" + BuildConfig.VERSION_NAME;
    private static final int MAX_URL = 300; // Discord's large_image limit

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Set<String> inFlight = new HashSet<>();
    /** key -> url, "" when nothing was found. */
    private static final Map<String, String> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> e) {
            return size() > 300;
        }
    };
    private static long lastMusicBrainz;

    private Covers() {}

    /** Cached URL ("" = none), or null if not looked up yet. */
    static synchronized String cached(Track t) {
        return cache.get(key(t));
    }

    /** Looks up in the background; calls back with the URL ("" if none) on the lookup thread. */
    static synchronized void lookup(Track t, Consumer<String> done) {
        String key = key(t);
        if (!inFlight.add(key)) return;
        executor.execute(() -> {
            String url = "";
            boolean failed = false;
            try {
                url = find(t);
            } catch (Exception e) {
                failed = true; // not cached, so the next play retries
                Log.w(TAG, "cover lookup failed: " + e);
            }
            if (url.length() > MAX_URL) url = "";
            Log.i(TAG, "cover for " + t.title() + ": " + (url.isEmpty() ? "none" : url));
            synchronized (Covers.class) {
                inFlight.remove(key);
                if (!failed) cache.put(key, url);
            }
            done.accept(url);
        });
    }

    private static String key(Track t) {
        return t.artist() + '\n' + t.title() + '\n' + t.album();
    }

    private static String find(Track t) throws Exception {
        String url = "";
        try {
            url = iTunes(t);
        } catch (IOException e) {
            Log.w(TAG, "iTunes failed: " + e);
        }
        return url.isEmpty() ? musicBrainz(t) : url;
    }

    // --- iTunes Search API: no key, artworkUrl100 can be resized via the path. ---

    private static String iTunes(Track t) throws Exception {
        String term = enc(primaryArtist(t.artist()) + " " + t.title());
        JSONObject json = new JSONObject(get(
                "https://itunes.apple.com/search?media=music&entity=song&limit=15&term=" + term));
        JSONArray results = json.optJSONArray("results");
        if (results == null) return "";

        String best = "";
        int bestScore = 0;
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.getJSONObject(i);
            int score = score(t, r.optString("trackName"), r.optString("artistName"),
                    r.optString("collectionName"));
            String art = r.optString("artworkUrl100");
            if (score > bestScore && !art.isEmpty()) {
                bestScore = score;
                best = art.replace("100x100bb", "512x512bb");
            }
        }
        return best;
    }

    // --- MusicBrainz (1 request/s) + Cover Art Archive. ---

    private static String musicBrainz(Track t) throws Exception {
        String query = "recording:\"" + lucene(t.title()) + "\" AND artist:\"" + lucene(primaryArtist(t.artist())) + "\"";
        JSONObject json = new JSONObject(musicBrainzGet(
                "https://musicbrainz.org/ws/2/recording?fmt=json&limit=10&query=" + enc(query)));
        JSONArray recordings = json.optJSONArray("recordings");
        if (recordings == null) return "";

        // Rank releases by how well their recording matches; album match ranks higher.
        LinkedHashMap<String, Integer> releases = new LinkedHashMap<>();
        for (int i = 0; i < recordings.length(); i++) {
            JSONObject rec = recordings.getJSONObject(i);
            String artist = artistCredit(rec.optJSONArray("artist-credit"));
            JSONArray rels = rec.optJSONArray("releases");
            if (rels == null) continue;
            for (int j = 0; j < rels.length(); j++) {
                JSONObject rel = rels.getJSONObject(j);
                int score = score(t, rec.optString("title"), artist, rel.optString("title"));
                if (score > 0) releases.merge(rel.getString("id"), score, Math::max);
            }
        }

        int checked = 0;
        for (String id : releases.entrySet().stream()
                .sorted((a, b) -> b.getValue() - a.getValue())
                .map(Map.Entry::getKey).toList()) {
            if (checked++ >= 4) break;
            String url = coverArtArchive(id);
            if (!url.isEmpty()) return url;
        }
        return "";
    }

    private static String coverArtArchive(String releaseId) throws IOException {
        HttpURLConnection c = open("https://coverartarchive.org/release/" + releaseId + "/front-500");
        c.setRequestMethod("HEAD");
        c.setInstanceFollowRedirects(false);
        int code = c.getResponseCode();
        String location = c.getHeaderField("Location");
        c.disconnect();
        if (code / 100 != 3 || location == null) return "";
        // Hand Discord the final image location rather than a redirect.
        return location.replaceFirst("^http://", "https://");
    }

    private static String artistCredit(JSONArray credits) {
        if (credits == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < credits.length(); i++) {
            JSONObject c = credits.optJSONObject(i);
            if (c == null) continue;
            sb.append(c.optString("name")).append(c.optString("joinphrase"));
        }
        return sb.toString();
    }

    private static synchronized String musicBrainzGet(String url) throws IOException {
        long wait = lastMusicBrainz + 1100 - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        try {
            return get(url);
        } catch (IOException e) {
            // 503 is MusicBrainz's rate limiter; one slow retry.
            if (!String.valueOf(e.getMessage()).startsWith("HTTP 503")) throw e;
            try {
                Thread.sleep(3000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            return get(url);
        } finally {
            lastMusicBrainz = System.currentTimeMillis();
        }
    }

    // --- Matching ---

    /** 0 = reject. Title and at least one artist must match; album adds a point. */
    private static int score(Track t, String title, String artist, String album) {
        int titleScore;
        if (norm(title).equals(norm(t.title()))
                || norm(noFeat(title)).equals(norm(noFeat(t.title())))) titleScore = 3;
        else if (!base(t.title()).isEmpty() && base(title).equals(base(t.title()))) titleScore = 1;
        else return 0;

        String theirs = norm(artist);
        boolean artistMatch = false;
        for (String part : t.artist().split("(?i)\\s*(;|,|&|/|\\bfeat\\.?|\\bft\\.?|\\bx\\b|×)\\s*")) {
            String p = norm(part);
            if (!p.isEmpty() && (theirs.contains(p) || p.contains(theirs) && !theirs.isEmpty())) {
                artistMatch = true;
                break;
            }
        }
        if (!artistMatch) return 0;

        boolean albumMatch = !t.album().isEmpty() && norm(album).equals(norm(t.album()));
        return titleScore + 2 + (albumMatch ? 2 : 0);
    }

    private static String primaryArtist(String artist) {
        return artist.split("(?i)\\s*(;|,|&|/|\\bfeat\\.?|\\bft\\.?)\\s*")[0];
    }

    /** Drops "(feat. X)" / "[ft. X]" groups, which stores add or omit inconsistently. */
    private static String noFeat(String s) {
        return s.replaceAll("(?i)\\s*[(\\[](feat|ft|with)\\b[^)\\]]*[)\\]]", "");
    }

    /** Title without "(...)", "[...]" or " - ..." parts. */
    private static String base(String s) {
        return norm(s.replaceAll("\\([^)]*\\)|\\[[^]]*]|\\s-\\s.*$", ""));
    }

    private static String norm(String s) {
        String d = Normalizer.normalize(s, Normalizer.Form.NFKD).replaceAll("\\p{M}", "");
        return d.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static String lucene(String s) {
        return s.replaceAll("([+\\-!(){}\\[\\]^\"~*?:\\\\/]|&&|\\|\\|)", "\\\\$1");
    }

    // --- HTTP ---

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json");
        return c;
    }

    private static String get(String url) throws IOException {
        HttpURLConnection c = open(url);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code + " for " + url);
            try (InputStream in = c.getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }
}
