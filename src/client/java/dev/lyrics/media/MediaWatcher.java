package dev.lyrics.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lyrics.LyricsConfig;
import dev.lyrics.YandexLyricsMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads Windows media sessions (SMTC) through a tiny PowerShell helper. */
public final class MediaWatcher {
    public record Session(String app, String title, String artist, long pos, long dur, boolean playing, String cover, long atNanos) {
        public long positionNow() {
            long p = playing ? pos + (System.nanoTime() - atNanos) / 1_000_000L : pos;
            if (dur > 0 && p > dur) p = dur;
            return Math.max(0, p);
        }
    }

    private volatile List<Session> sessions = List.of();
    private volatile Process process;
    private boolean started;

    public boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public synchronized void start() {
        if (started) return;
        started = true;
        if (!isWindows()) {
            YandexLyricsMod.LOG.warn("Not Windows: media session reading is unavailable");
            return;
        }
        Thread t = new Thread(this::loop, "YandexLyrics-Media");
        t.setDaemon(true);
        t.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Process p = process;
            if (p != null) p.destroyForcibly();
        }));
    }

    private void loop() {
        while (true) {
            try {
                Path script = FabricLoader.getInstance().getConfigDir().resolve("yandexlyrics-smtc.ps1");
                try (InputStream in = MediaWatcher.class.getResourceAsStream("/assets/yandexlyrics/smtc.ps1")) {
                    if (in == null) throw new IllegalStateException("smtc.ps1 missing in jar");
                    Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
                }
                ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                        "-ExecutionPolicy", "Bypass", "-File", script.toString());
                pb.redirectErrorStream(false);
                process = pb.start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        parse(line.trim());
                    }
                }
            } catch (Exception e) {
                YandexLyricsMod.LOG.warn("Media watcher error", e);
            }
            sessions = List.of();
            try {
                Thread.sleep(5000);
            } catch (InterruptedException ignored) {
                return;
            }
        }
    }

    private void parse(String line) {
        if (line.isEmpty()) return;
        try {
            JsonElement root = JsonParser.parseString(line);
            JsonArray arr = root.isJsonArray() ? root.getAsJsonArray() : new JsonArray();
            if (root.isJsonObject()) arr.add(root);
            long now = System.nanoTime();
            List<Session> list = new ArrayList<>();
            for (JsonElement e : arr) {
                JsonObject o = e.getAsJsonObject();
                list.add(new Session(str(o, "app"), str(o, "title"), str(o, "artist"),
                        lng(o, "pos"), lng(o, "dur"), o.has("playing") && o.get("playing").getAsBoolean(), str(o, "cover"), now));
            }
            sessions = list;
        } catch (Exception ignored) {
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static long lng(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsLong() : 0L;
    }

    private static boolean isYandex(String app) {
        String a = app.toLowerCase(Locale.ROOT);
        return a.contains("yandex") || a.contains("яндекс");
    }

    /** Best matching session or null. */
    public Session current() {
        LyricsConfig cfg = LyricsConfig.get();
        Session best = null;
        for (Session s : sessions) {
            if (s.title().isBlank()) continue;
            if (cfg.onlyYandex && !isYandex(s.app())) continue;
            if (best == null || (s.playing() && !best.playing())) best = s;
        }
        return best;
    }

    // ---------------------------------------------------------------- управление плеером

    private Path cmdPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("yandexlyrics-cmd.txt");
    }

    private void send(String cmd, String app, long arg) {
        if (!isWindows() || app == null || app.isBlank()) return;
        try {
            Path tmp = cmdPath().resolveSibling("yandexlyrics-cmd.tmp");
            Files.writeString(tmp, cmd + "|" + app + "|" + arg);
            Files.move(tmp, cmdPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            YandexLyricsMod.LOG.warn("Can't send media command", e);
        }
    }

    public void playPause(Session s) { if (s != null) send("playpause", s.app(), 0); }

    public void next(Session s) { if (s != null) send("next", s.app(), 0); }

    public void previous(Session s) { if (s != null) send("prev", s.app(), 0); }

    public void seek(Session s, long ms) { if (s != null) send("seek", s.app(), ms); }

    public Path coverFile(Session s) {
        if (s == null || s.cover() == null || s.cover().isBlank()) return null;
        Path p = FabricLoader.getInstance().getConfigDir().resolve(s.cover());
        return Files.exists(p) ? p : null;
    }

    public List<String> debugApps() {
        List<String> out = new ArrayList<>();
        for (Session s : sessions) out.add(s.app());
        return out;
    }
}
