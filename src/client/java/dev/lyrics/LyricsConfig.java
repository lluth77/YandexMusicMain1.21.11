package dev.lyrics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class LyricsConfig {
    public record Theme(String name, int a, int b) {}

    public static final Theme[] THEMES = {
            new Theme("Неон", 0xFF3D9A, 0x2EF2FF),
            new Theme("Закат", 0xFFB347, 0xFF3D6E),
            new Theme("Мята", 0x3DFFB0, 0x2EC8FF),
            new Theme("Фиолет", 0xC084FC, 0x6C7BFF),
            new Theme("Лайм", 0xE6FF3D, 0x3DFF7A),
            new Theme("Лёд", 0xFFFFFF, 0x9AD7FF),
            new Theme("Океан", 0x4FACFE, 0x00F2FE),
            new Theme("Золото", 0xFFD86F, 0xFC6262),
            new Theme("Вишня", 0xFF512F, 0xDD2476),
            new Theme("Сакура", 0xFFC3E0, 0xFF8FB8),
            new Theme("Лаванда", 0xA18CD1, 0xFBC2EB),
            new Theme("Изумруд", 0x11998E, 0x38EF7D)
    };

    public static final int MODE_WORLD = 0, MODE_HUD = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static LyricsConfig instance;

    public boolean enabled = true;
    /** 0 — строки висят в мире (3D), 1 — строки на экране (HUD). Показывается только выбранный режим. */
    public int displayMode = MODE_WORLD;
    public float hudY = 0.72f;
    public int theme = 0;
    public float scale = 0.8f;
    public int opacity = 100;
    public int lines = 5;
    public float spacing = 1.0f;
    public boolean karaoke = true;
    public boolean panel = true;
    public boolean showTrack = true;
    public boolean onlyYandex = true;
    public boolean pinned = false;
    public boolean worldAligned = true;
    public float distance = 4f;
    public float height = 0.4f;
    public float offsetX = 0f;
    public float followSpeed = 5f;
    public int syncMs = 0;

    public static LyricsConfig get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("yandexlyrics.json");
    }

    private static LyricsConfig load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                LyricsConfig c = GSON.fromJson(Files.readString(p), LyricsConfig.class);
                if (c != null) {
                    c.clamp();
                    return c;
                }
            }
        } catch (Exception e) {
            YandexLyricsMod.LOG.warn("Can't read config, using defaults", e);
        }
        return new LyricsConfig();
    }

    public void save() {
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (Exception e) {
            YandexLyricsMod.LOG.warn("Can't save config", e);
        }
    }

    public void clamp() {
        theme = Math.floorMod(theme, THEMES.length);
        displayMode = displayMode == MODE_HUD ? MODE_HUD : MODE_WORLD;
        hudY = Math.max(0.1f, Math.min(0.95f, hudY));
        scale = Math.max(0.3f, Math.min(2.5f, scale));
        opacity = Math.max(10, Math.min(100, opacity));
        lines = Math.max(1, Math.min(9, lines));
        if (lines % 2 == 0) lines++;
        spacing = Math.max(0.8f, Math.min(1.8f, spacing));
        distance = Math.max(1f, Math.min(12f, distance));
        height = Math.max(-2f, Math.min(3f, height));
        offsetX = Math.max(-6f, Math.min(6f, offsetX));
        followSpeed = Math.max(1f, Math.min(30f, followSpeed));
        syncMs = Math.max(-3000, Math.min(3000, syncMs));
    }

    public void reset() {
        LyricsConfig d = new LyricsConfig();
        enabled = d.enabled; displayMode = d.displayMode; hudY = d.hudY; theme = d.theme; scale = d.scale; opacity = d.opacity; lines = d.lines;
        spacing = d.spacing; karaoke = d.karaoke; panel = d.panel; showTrack = d.showTrack;
        onlyYandex = d.onlyYandex; pinned = d.pinned; worldAligned = d.worldAligned; distance = d.distance; height = d.height;
        offsetX = d.offsetX; followSpeed = d.followSpeed; syncMs = d.syncMs;
    }
}
