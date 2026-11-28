package dev.lyrics.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lyrics.YandexLyricsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Загружает обложку текущего трека (PNG 256x256, подготовленный smtc.ps1) как текстуру. */
public final class CoverArt {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("yandexlyrics", "cover_dynamic");
    private static String loaded = "";
    private static boolean ok;

    private CoverArt() {}

    /** Возвращает текстуру обложки или null, если её нет / не удалось прочитать. */
    public static Identifier get(Path file) {
        if (file == null) return null;
        String key = file.toString();
        if (!key.equals(loaded)) {
            loaded = key;
            ok = false;
            try (InputStream in = Files.newInputStream(file)) {
                NativeImage img = NativeImage.read(in);
                Minecraft.getInstance().getTextureManager()
                        .register(ID, new DynamicTexture(() -> "yandexlyrics cover", img));
                ok = true;
            } catch (Exception e) {
                YandexLyricsMod.LOG.warn("Can't load cover {}", key, e);
            }
        }
        return ok ? ID : null;
    }
}
