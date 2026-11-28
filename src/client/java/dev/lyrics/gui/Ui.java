package dev.lyrics.gui;

import dev.lyrics.LyricsConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

public final class Ui {
    private Ui() {}

    /** Мягкий округлый шрифт мода (если файл шрифта не найден — откат на стандартный). */
    public static final FontDescription FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("yandexlyrics", "rounded"));
    public static final Style BASE = Style.EMPTY.withFont(FONT);

    public static LyricsConfig.Theme th() {
        LyricsConfig c = LyricsConfig.get();
        return LyricsConfig.THEMES[Math.floorMod(c.theme, LyricsConfig.THEMES.length)];
    }

    // ------------------------------------------------------------ text

    public static MutableComponent t(String s) {
        return Component.literal(s).withStyle(BASE);
    }

    public static int w(Font f, String s) {
        return f.width(t(s));
    }

    public static String fit(Font f, String s, int maxW) {
        if (w(f, s) <= maxW) return s;
        String e = "…";
        int end = s.length();
        while (end > 0 && w(f, s.substring(0, end) + e) > maxW) end--;
        return s.substring(0, Math.max(0, end)).stripTrailing() + e;
    }

    public static void text(GuiGraphics g, Font f, String s, int x, int y, int color) {
        g.drawString(f, t(s), x, y, color, false);
    }

    public static void textR(GuiGraphics g, Font f, String s, int xRight, int y, int color) {
        g.drawString(f, t(s), xRight - w(f, s), y, color, false);
    }

    public static void textC(GuiGraphics g, Font f, String s, int cx, int y, int color) {
        g.drawString(f, t(s), cx - w(f, s) / 2, y, color, false);
    }

    // ------------------------------------------------------------ colors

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

    /** Умножает альфу готового ARGB. */
    public static int fade(int argb, float k) {
        int a = Math.round(((argb >>> 24) & 255) * Math.max(0f, Math.min(1f, k)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        float u = 1f - t;
        return 1f - u * u * u;
    }

    // ------------------------------------------------------------ gradient text

    /** Text with per-character gradient; first f*len chars are colored, the rest use {@code rest}. */
    public static MutableComponent karaoke(String s, float f, int c1, int c2, int rest) {
        int[] cps = s.codePoints().toArray();
        int n = cps.length;
        int filled = Math.round(f * n);
        MutableComponent out = Component.empty();
        for (int i = 0; i < n; i++) {
            int col = i < filled ? mix(c1, c2, n <= 1 ? 0f : i / (float) (n - 1)) : rest;
            out.append(Component.literal(new String(Character.toChars(cps[i]))).withStyle(BASE.withColor(col)));
        }
        return out;
    }

    public static MutableComponent gradient(String s, int c1, int c2) {
        return karaoke(s, 1f, c1, c2, 0xFFFFFF);
    }

    // ------------------------------------------------------------ shapes

    /** Скруглённый прямоугольник со сглаженными краями углов. */
    public static void rrect(GuiGraphics g, int x, int y, int w, int h, int r, int argb) {
        r = Math.min(r, Math.min(w, h) / 2);
        if (w <= 0 || h <= 0) return;
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, argb);
            return;
        }
        g.fill(x, y + r, x + w, y + h - r, argb);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double inset = r - Math.sqrt(Math.max(0, r * (double) r - dy * dy));
            int full = (int) Math.ceil(inset);
            float partial = 1f - (float) (inset - Math.floor(inset));
            if (inset - Math.floor(inset) < 1e-6) partial = 0f;
            int edge = (int) Math.floor(inset);
            for (int row = 0; row < 2; row++) {
                int yy = row == 0 ? y + i : y + h - i - 1;
                g.fill(x + full, yy, x + w - full, yy + 1, argb);
                if (partial > 0f) {
                    int pa = fade(argb, partial);
                    g.fill(x + edge, yy, x + edge + 1, yy + 1, pa);
                    g.fill(x + w - edge - 1, yy, x + w - edge, yy + 1, pa);
                }
            }
        }
    }

    public static void circle(GuiGraphics g, int cx, int cy, int r, int argb) {
        rrect(g, cx - r, cy - r, r * 2, r * 2, r, argb);
    }

    /** Закрашивает углы вне скруглённой рамки (чтобы скруглить картинку). */
    public static void cornerMask(GuiGraphics g, int x, int y, int w, int h, int r, int argb) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double inset = r - Math.sqrt(Math.max(0, r * (double) r - dy * dy));
            int edge = (int) Math.floor(inset);
            float cover = 1f - (float) (inset - edge);
            for (int row = 0; row < 2; row++) {
                int yy = row == 0 ? y + i : y + h - i - 1;
                if (edge > 0) {
                    g.fill(x, yy, x + edge, yy + 1, argb);
                    g.fill(x + w - edge, yy, x + w, yy + 1, argb);
                }
                int pa = fade(argb, 1f - cover);
                g.fill(x + edge, yy, x + edge + 1, yy + 1, pa);
                g.fill(x + w - edge - 1, yy, x + w - edge, yy + 1, pa);
            }
        }
    }

    /** Horizontal gradient between two RGB colors. */
    public static void hgrad(GuiGraphics g, int x, int y, int w, int h, int c1, int c2, float alpha) {
        hgradRange(g, x, y, w, h, c1, c2, alpha);
    }

    public static void hgradRange(GuiGraphics g, int x, int y, int w, int h, int c1, int c2, float alpha) {
        for (int i = 0; i < w; i += 2) {
            int e = Math.min(w, i + 2);
            float t = (i + e) / 2f / Math.max(1, w);
            g.fill(x + i, y, x + e, y + h, argb(alpha, mix(c1, c2, t)));
        }
    }

    /** Овальная (pill) полоса с горизонтальным градиентом и закруглёнными концами. */
    public static void pillGrad(GuiGraphics g, int x, int y, int w, int h, int c1, int c2, float alpha) {
        if (w <= 0) return;
        int r = h / 2;
        if (w < h) {
            circle(g, x + w / 2, y + r, Math.max(1, w / 2), argb(alpha, c1));
            return;
        }
        for (int i = 0; i < w; ) {
            int step = (i < r || i >= w - r) ? 1 : 3;
            int e = Math.min(w, i + step);
            float t = (i + e) / 2f / Math.max(1, w);
            int top = y, bot = y + h;
            if (i < r) {
                double dx = r - i - 0.5;
                int inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * (double) r - dx * dx)));
                top += inset;
                bot -= inset;
            } else if (i >= w - r) {
                double dx = i + 0.5 - (w - r);
                int inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * (double) r - dx * dx)));
                top += inset;
                bot -= inset;
            }
            g.fill(x + i, top, x + e, bot, argb(alpha, mix(c1, c2, t)));
            i = e;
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

    // ------------------------------------------------------------ icons (рисуются фигурами, не символами)

    /** Треугольник «играть», смотрит вправо. size — высота. */
    public static void iconPlay(GuiGraphics g, int cx, int cy, int size, int argb) {
        int hh = size / 2;
        int width = Math.round(size * 0.85f);
        int x0 = cx - width / 2 + 1;
        for (int i = -hh; i < hh; i++) {
            float k = 1f - Math.abs(i + 0.5f) / hh;
            int len = Math.max(1, Math.round(width * k));
            g.fill(x0, cy + i, x0 + len, cy + i + 1, argb);
        }
    }

    public static void iconPause(GuiGraphics g, int cx, int cy, int size, int argb) {
        int bw = Math.max(2, size / 4);
        int gap = Math.max(2, size / 4);
        rrect(g, cx - gap / 2 - bw, cy - size / 2, bw, size, bw / 2, argb);
        rrect(g, cx + gap / 2 + (gap % 2), cy - size / 2, bw, size, bw / 2, argb);
    }

    /** Следующий (dir=1) / предыдущий (dir=-1) трек. */
    public static void iconSkip(GuiGraphics g, int cx, int cy, int size, int dir, int argb) {
        int hh = size / 2;
        int width = Math.round(size * 0.7f);
        int bar = Math.max(2, size / 5);
        int total = width + 2 + bar;
        int left = cx - total / 2;
        if (dir > 0) {
            for (int i = -hh; i < hh; i++) {
                float k = 1f - Math.abs(i + 0.5f) / hh;
                int len = Math.max(1, Math.round(width * k));
                g.fill(left, cy + i, left + len, cy + i + 1, argb);
            }
            rrect(g, left + width + 2, cy - hh, bar, size, bar / 2, argb);
        } else {
            rrect(g, left, cy - hh, bar, size, bar / 2, argb);
            int tx = left + bar + 2;
            for (int i = -hh; i < hh; i++) {
                float k = 1f - Math.abs(i + 0.5f) / hh;
                int len = Math.max(1, Math.round(width * k));
                g.fill(tx + width - len, cy + i, tx + width, cy + i + 1, argb);
            }
        }
    }
}
