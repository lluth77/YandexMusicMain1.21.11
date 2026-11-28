package dev.lyrics.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lyrics.YandexLyricsMod;
import dev.lyrics.media.MediaWatcher;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Loads synced lyrics (LRC) from LRCLIB for the current track. */
public final class LyricsService {
    public enum Status { IDLE, LOADING, READY, MISSING }

    public record Line(long t, String text) {}

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final Map<String, List<Line>> cache = new ConcurrentHashMap<>();
    private volatile String currentKey = "";
    private volatile List<Line> lines = List.of();
    private volatile Status status = Status.IDLE;
    private volatile long retryAt;

    public List<Line> lines() { return lines; }

    public Status status() { return status; }

    public void update(MediaWatcher.Session s) {
        if (s == null || s.title().isBlank()) return;
        String key = (s.artist() + "|" + s.title()).toLowerCase(Locale.ROOT);
        if (key.equals(currentKey)) {
            if (retryAt != 0 && System.currentTimeMillis() > retryAt) {
                retryAt = 0;
                cache.remove(key);
            } else {
                return;
            }
        }
        currentKey = key;
        retryAt = 0;
        List<Line> cached = cache.get(key);
        if (cached != null) {
            lines = cached;
            status = cached.isEmpty() ? Status.MISSING : Status.READY;
            return;
        }
        lines = List.of();
        status = Status.LOADING;
        final String artist = s.artist(), title = s.title();
        final long dur = s.dur();
        CompletableFuture.runAsync(() -> fetch(key, artist, title, dur));
    }

    private void fetch(String key, String artist, String title, long durMs) {
        List<Line> result;
        boolean netFail = false;
        try {
            String synced = lookup(artist, title, durMs);
            result = synced == null ? List.of() : LrcParser.parse(synced);
        } catch (Exception e) {
            YandexLyricsMod.LOG.warn("Lyrics lookup failed: {}", e.toString());
            result = List.of();
            netFail = true;
        }
        if (!netFail) cache.put(key, result);
        if (key.equals(currentKey)) {
            lines = result;
            status = result.isEmpty() ? Status.MISSING : Status.READY;
            if (netFail) retryAt = System.currentTimeMillis() + 20_000;
        }
    }

    private static String lookup(String artist, String title, long durMs) throws Exception {
        long durSec = Math.round(durMs / 1000.0);
        String url = "https://lrclib.net/api/get?artist_name=" + enc(artist) + "&track_name=" + enc(title)
                + (durSec > 0 ? "&duration=" + durSec : "");
        String synced = syncedFrom(get(url));
        if (synced != null) return synced;

        String clean = title.replaceAll("\\s*[\\(\\[].*?[\\)\\]]", "").trim();
        String body = get("https://lrclib.net/api/search?q=" + enc((artist + " " + clean).trim()));
        if (body == null) return null;
        JsonElement root = JsonParser.parseString(body);
        if (!root.isJsonArray()) return null;
        JsonArray arr = root.getAsJsonArray();
        String best = null;
        double bestDiff = Double.MAX_VALUE;
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            JsonElement sl = o.get("syncedLyrics");
            if (sl == null || !sl.isJsonPrimitive() || sl.getAsString().isBlank()) continue;
            double d = o.has("duration") && o.get("duration").isJsonPrimitive() ? o.get("duration").getAsDouble() : 0;
            double diff = durSec > 0 ? Math.abs(d - durSec) : 0;
            if (diff < bestDiff) {
                bestDiff = diff;
                best = sl.getAsString();
            }
        }
        return best;
    }

    private static String syncedFrom(String json) {
        if (json == null) return null;
        JsonElement root = JsonParser.parseString(json);
        if (!root.isJsonObject()) return null;
        JsonElement el = root.getAsJsonObject().get("syncedLyrics");
        if (el != null && el.isJsonPrimitive() && !el.getAsString().isBlank()) return el.getAsString();
        return null;
    }

    private static String get(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "YandexLyrics3D/1.0 (Minecraft Fabric mod)")
                .GET().build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() == 404) return null;
        if (resp.statusCode() != 200) throw new IOException("HTTP " + resp.statusCode());
        return resp.body();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** Index of the last line whose time is <= pos, or -1. */
    public static int indexAt(List<Line> lines, long pos) {
        int lo = 0, hi = lines.size() - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).t() <= pos) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans;
    }
}
