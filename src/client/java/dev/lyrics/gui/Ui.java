package dev.lyrics.gui;

import dev.lyrics.LyricsConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public final class Ui {
    private Ui() {}

    public static LyricsConfig.Theme th() {
        LyricsConfig c = LyricsConfig.get();
        return LyricsConfig.THEMES[Math.floorMod(c.theme, LyricsConfig.THEMES.length)];
    }

    /** Mixes two 0xRRGGBB colors, result is 0xRRGGBB. */
    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    public static int argb(float alpha, int rgb) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    /** Text with per-character gradient; first f*len chars are colored, the rest use {@code rest}. */
    public static MutableComponent karaoke(String s, float f, int c1, int c2, int rest) {
        int[] cps = s.codePoints().toArray();
        int n = cps.length;
        int filled = Math.round(f * n);
        MutableComponent out = Component.empty();
        for (int i = 0; i < n; i++) {
            int col = i < filled ? mix(c1, c2, n <= 1 ? 0f : i / (float) (n - 1)) : rest;
            out.append(Component.literal(new String(Character.toChars(cps[i]))).withStyle(Style.EMPTY.withColor(col)));
        }
        return out;
    }

    public static MutableComponent gradient(String s, int c1, int c2) {
        return karaoke(s, 1f, c1, c2, 0xFFFFFF);
    }

    public static void rrect(GuiGraphics g, int x, int y, int w, int h, int r, int argb) {
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, argb);
            return;
        }
        g.fill(x, y + r, x + w, y + h - r, argb);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * (double) r - dy * dy));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, argb);
            g.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, argb);
        }
    }

    /** Horizontal gradient between two RGB colors. */
    public static void hgrad(GuiGraphics g, int x, int y, int w, int h, int c1, int c2, float alpha) {
        hgradRange(g, x, y, w, h, c1, c2, alpha);
    }

    public static void hgradRange(GuiGraphics g, int x, int y, int w, int h, int c1, int c2, float alpha) {
        for (int i = 0; i < w; i += 3) {
            int e = Math.min(w, i + 3);
            float t = (i + e) / 2f / Math.max(1, w);
            g.fill(x + i, y, x + e, y + h, argb(alpha, mix(c1, c2, t)));
        }
    }

    /** Filled circle with a horizontal gradient. */
    public static void circleGrad(GuiGraphics g, int x, int y, int d, int c1, int c2) {
        double rad = d / 2.0;
        for (int i = 0; i < d; i++) {
            double dy = i + 0.5 - rad;
            double hw = Math.sqrt(Math.max(0, rad * rad - dy * dy));
            int x0 = (int) Math.round(rad - hw);
            int w = d - 2 * x0;
            if (w <= 0) continue;
            int a = mix(c1, c2, x0 / (float) d);
            int b = mix(c1, c2, (d - x0) / (float) d);
            hgradRange(g, x + x0, y + i, w, 1, a, b, 1f);
        }
    }
}
