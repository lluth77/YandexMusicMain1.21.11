package dev.lyrics;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lyrics.gui.SettingsScreen;
import dev.lyrics.lyrics.LyricsService;
import dev.lyrics.media.MediaWatcher;
import dev.lyrics.render.LyricsRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class YandexLyricsMod implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("YandexLyrics3D");
    public static final MediaWatcher WATCHER = new MediaWatcher();
    public static final LyricsService LYRICS = new LyricsService();

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("yandexlyrics", "main")
    );

    @Override
    public void onInitializeClient() {
        LyricsConfig cfg = LyricsConfig.get();
        WATCHER.start();
        LyricsRenderer.init();

        KeyMapping settings = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.yandexlyrics.settings", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_END, CATEGORY));
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.yandexlyrics.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_HOME, CATEGORY));
        KeyMapping pin = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.yandexlyrics.pin", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_INSERT, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            LYRICS.update(WATCHER.current());
            while (settings.consumeClick()) {
                if (mc.screen == null) mc.setScreen(new SettingsScreen());
            }
            while (toggle.consumeClick()) {
                cfg.enabled = !cfg.enabled;
                cfg.save();
                msg(mc, cfg.enabled ? "Текст песен: включён" : "Текст песен: выключен");
            }
            while (pin.consumeClick()) {
                cfg.pinned = !cfg.pinned;
                if (cfg.pinned) LyricsRenderer.pinHere();
                cfg.save();
                msg(mc, cfg.pinned ? "Текст закреплён на месте" : "Текст следует за тобой");
            }
        });
    }

    private static void msg(Minecraft mc, String s) {
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(s), true);
    }
}
