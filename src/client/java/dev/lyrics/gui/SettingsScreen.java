package dev.lyrics.gui;

import dev.lyrics.LyricsConfig;
import dev.lyrics.YandexLyricsMod;
import dev.lyrics.media.MediaWatcher;
import dev.lyrics.render.LyricsRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Modern settings screen, opened with the End key. The world keeps rendering behind it as a live preview. */
public class SettingsScreen extends Screen {
    private static final int PX = 14, PY = 14, PW = 300, PH = 372;
    private static final String[] TABS = {"Вид", "Позиция", "Прочее"};

    private final LyricsConfig cfg = LyricsConfig.get();
    private final List<Ctl> ctls = new ArrayList<>();
    private final float[] tabHover = new float[3];
    private final long openT = System.nanoTime();
    private long lastN;
    private int tab;
    private int slide;
    private Ctl active;

    public SettingsScreen() {
        super(Component.literal("Lyrics 3D"));
    }

    @Override
    protected void init() {
        LyricsRenderer.setDemo(true);
        build();
    }

    @Override
    public void removed() {
        LyricsRenderer.setDemo(false);
        cfg.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // no dimming: the world is the live preview
    }

    // ------------------------------------------------------------------ layout

    private void build() {
        ctls.clear();
        int x = PX + 18, w = PW - 36, y = PY + 108;
        switch (tab) {
            case 0 -> {
                ctls.add(new ThemeRow(x, y, w));
                y += 58;
                ctls.add(slider(x, y, w, "Прозрачность", 10, 100, 5, () -> (float) cfg.opacity,
                        v -> cfg.opacity = Math.round(v), v -> Math.round(v) + "%"));
                y += 30;
                ctls.add(slider(x, y, w, "Размер", 0.3f, 2.5f, 0.05f, () -> cfg.scale,
                        v -> cfg.scale = v, v -> String.format(Locale.ROOT, "%.2f×", v)));
                y += 30;
                ctls.add(slider(x, y, w, "Строк на экране", 1, 9, 2, () -> (float) cfg.lines,
                        v -> cfg.lines = Math.round(v), v -> String.valueOf(Math.round(v))));
                y += 30;
                ctls.add(slider(x, y, w, "Интервал между строками", 0.8f, 1.8f, 0.05f, () -> cfg.spacing,
                        v -> cfg.spacing = v, v -> String.format(Locale.ROOT, "%.2f", v)));
                y += 30;
                ctls.add(new Toggle(x, y, w, "Подсветка по словам (караоке)", () -> cfg.karaoke, v -> cfg.karaoke = v));
                y += 24;
                ctls.add(new Toggle(x, y, w, "Тёмная подложка", () -> cfg.panel, v -> cfg.panel = v));
            }
            case 1 -> {
                ctls.add(new Segmented(x, y, w, "Режим", new String[]{"Следует за мной", "Закреплён"},
                        () -> cfg.pinned ? 1 : 0, i -> {
                            cfg.pinned = i == 1;
                            if (cfg.pinned) LyricsRenderer.pinHere();
                        }));
                y += 44;
                ctls.add(slider(x, y, w, "Расстояние", 1, 12, 0.25f, () -> cfg.distance,
                        v -> cfg.distance = v, v -> String.format(Locale.ROOT, "%.2f м", v)));
                y += 30;
                ctls.add(slider(x, y, w, "Высота", -2, 3, 0.05f, () -> cfg.height,
                        v -> cfg.height = v, v -> String.format(Locale.ROOT, "%+.2f м", v)));
                y += 30;
                ctls.add(slider(x, y, w, "Сдвиг вбок", -6, 6, 0.1f, () -> cfg.offsetX,
                        v -> cfg.offsetX = v, v -> String.format(Locale.ROOT, "%+.1f м", v)));
                y += 30;
                ctls.add(slider(x, y, w, "Скорость следования", 1, 30, 1, () -> cfg.followSpeed,
                        v -> cfg.followSpeed = v, v -> String.valueOf(Math.round(v))));
                y += 34;
                ctls.add(new Button(x, y, w, "Закрепить здесь и сейчас", () -> {
                    cfg.pinned = true;
                    LyricsRenderer.pinHere();
                    build();
                }));
            }
            default -> {
                ctls.add(new Toggle(x, y, w, "Показывать название трека", () -> cfg.showTrack, v -> cfg.showTrack = v));
                y += 24;
                ctls.add(new Toggle(x, y, w, "Только Яндекс Музыка", () -> cfg.onlyYandex, v -> cfg.onlyYandex = v));
                y += 30;
                ctls.add(slider(x, y, w, "Синхронизация текста", -3000, 3000, 50, () -> (float) cfg.syncMs,
                        v -> cfg.syncMs = Math.round(v), v -> String.format(Locale.ROOT, "%+d мс", Math.round(v))));
                y += 36;
                ctls.add(new Info(x, y, w));
                y += 54;
                ctls.add(new Button(x, y, w, "Сбросить все настройки", () -> {
                    cfg.reset();
                    cfg.save();
                    build();
                }));
            }
        }
    }

    private Slider slider(int x, int y, int w, String label, float min, float max, float step,
                          Supplier<Float> get, Consumer<Float> set, Function<Float, String> fmt) {
        return new Slider(x, y, w, label, min, max, step, get, set, fmt);
    }

    // ------------------------------------------------------------------ render

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        long n = System.nanoTime();
        float dt = lastN == 0 ? 0.016f : Math.min(0.1f, (n - lastN) / 1e9f);
        lastN = n;
        float t = Math.min(1f, (n - openT) / 3.0e8f);
        float e = 1f - (float) Math.pow(1f - t, 3);
        slide = Math.round((1f - e) * -(PW + 24));
        int lmx = mx - slide;

        LyricsConfig.Theme th = Ui.th();
        g.pose().pushMatrix();
        g.pose().translate((float) slide, 0f);

        // panel
        Ui.rrect(g, PX - 1, PY - 1, PW + 2, PH + 2, 15, Ui.argb(0.35f, th.b()));
        Ui.rrect(g, PX, PY, PW, PH, 14, 0xE80E0E16);
        Ui.hgrad(g, PX + 16, PY + 1, PW - 32, 2, th.a(), th.b(), 1f);

        // header
        g.pose().pushMatrix();
        g.pose().translate(PX + 18, PY + 14);
        g.pose().scale(1.7f, 1.7f);
        g.drawString(font, Ui.gradient("Lyrics 3D", th.a(), th.b()), 0, 0, 0xFFFFFFFF, true);
        g.pose().popMatrix();
        g.drawString(font, "Текст песен прямо в твоём мире", PX + 18, PY + 40, 0xFF8A8AA0, false);

        // now playing chip
        MediaWatcher.Session cur = YandexLyricsMod.WATCHER.current();
        Ui.rrect(g, PX + 18, PY + 54, PW - 36, 20, 10, 0x30FFFFFF);
        Ui.rrect(g, PX + 26, PY + 61, 6, 6, 3, cur != null ? (cur.playing() ? 0xFF3DFF7A : 0xFFFFC447) : 0xFF5A5A6E);
        String chip = cur == null ? "Ничего не играет"
                : (cur.artist().isBlank() ? "" : cur.artist() + " — ") + cur.title();
        g.drawString(font, font.plainSubstrByWidth(chip, PW - 36 - 28), PX + 38, PY + 60, 0xFFE8E8F4, false);

        // tabs
        int tw = (PW - 36 - 8) / 3;
        for (int i = 0; i < 3; i++) {
            int tx = PX + 18 + i * (tw + 4), ty = PY + 82;
            boolean hot = lmx >= tx && lmx < tx + tw && my >= ty && my < ty + 18;
            tabHover[i] += ((hot ? 1f : 0f) - tabHover[i]) * Math.min(1f, dt * 14f);
            if (i == tab) {
                Ui.rrect(g, tx, ty, tw, 18, 9, Ui.argb(0.95f, Ui.mix(th.a(), th.b(), 0.5f)));
                g.drawString(font, TABS[i], tx + (tw - font.width(TABS[i])) / 2, ty + 5, 0xFF0B0B14, false);
            } else {
                Ui.rrect(g, tx, ty, tw, 18, 9, Ui.argb(0.08f + 0.12f * tabHover[i], 0xFFFFFF));
                g.drawString(font, TABS[i], tx + (tw - font.width(TABS[i])) / 2, ty + 5,
                        Ui.argb(1f, Ui.mix(0xA0A0B8, 0xFFFFFF, tabHover[i])), false);
            }
        }

        for (Ctl c : ctls) c.render(g, font, lmx, my, dt);

        // footer
        String foot = "End — закрыть   Home — вкл/выкл   Insert — закрепить";
        g.drawString(font, foot, PX + (PW - font.width(foot)) / 2, PY + PH - 16, 0xFF60607A, false);

        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int btn = event.button();
        double lx = mx - slide;
        if (btn == 0) {
            int tw = (PW - 36 - 8) / 3;
            for (int i = 0; i < 3; i++) {
                int tx = PX + 18 + i * (tw + 4), ty = PY + 82;
                if (lx >= tx && lx < tx + tw && my >= ty && my < ty + 18) {
                    if (tab != i) {
                        tab = i;
                        build();
                    }
                    return true;
                }
            }
            for (Ctl c : new ArrayList<>(ctls)) {
                if (c.in(lx, my) && c.click(lx, my)) {
                    active = c;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mx = event.x();
        if (active != null) {
            active.drag(mx - slide);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (active != null) {
            active.release();
            active = null;
            cfg.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hx, double vy) {
        double lx = mx - slide;
        for (Ctl c : ctls) {
            if (c.in(lx, my) && c.scroll(vy)) {
                cfg.save();
                return true;
            }
        }
        return super.mouseScrolled(mx, my, hx, vy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_END) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    // ------------------------------------------------------------------ controls

    abstract static class Ctl {
        int x, y, w, h;
        float hov;

        Ctl(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        void anim(boolean hot, float dt) {
            hov += ((hot ? 1f : 0f) - hov) * Math.min(1f, dt * 14f);
        }

        abstract void render(GuiGraphics g, Font f, int mx, int my, float dt);

        boolean click(double mx, double my) { return false; }

        void drag(double mx) {}

        void release() {}

        boolean scroll(double amt) { return false; }
    }

    static final class Slider extends Ctl {
        final String label;
        final float min, max, step;
        final Supplier<Float> get;
        final Consumer<Float> set;
        final Function<Float, String> fmt;
        boolean dragging;

        Slider(int x, int y, int w, String label, float min, float max, float step,
               Supplier<Float> get, Consumer<Float> set, Function<Float, String> fmt) {
            super(x, y, w, 26);
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.get = get;
            this.set = set;
            this.fmt = fmt;
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            anim(in(mx, my) || dragging, dt);
            LyricsConfig.Theme th = Ui.th();
            g.drawString(f, label, x, y, Ui.argb(1f, Ui.mix(0xB4B4C8, 0xFFFFFF, hov)), false);
            String val = fmt.apply(get.get());
            g.drawString(f, val, x + w - f.width(val), y, Ui.argb(1f, th.b()), false);
            int ty = y + 16;
            Ui.rrect(g, x, ty, w, 4, 2, 0x40FFFFFF);
            float t = (get.get() - min) / (max - min);
            int fw = Math.round(w * Math.max(0f, Math.min(1f, t)));
            if (fw > 0) Ui.hgrad(g, x, ty, fw, 4, th.a(), th.b(), 1f);
            int kx = x + fw;
            int r = 4 + Math.round(hov * 1.5f);
            Ui.rrect(g, kx - r, ty + 2 - r, r * 2, r * 2, r, 0xFFFFFFFF);
            Ui.rrect(g, kx - 2, ty, 4, 4, 2, Ui.argb(1f, th.b()));
        }

        private void setFromMouse(double mx) {
            float t = (float) Math.max(0, Math.min(1, (mx - x) / w));
            apply(min + t * (max - min));
        }

        private void apply(float v) {
            v = Math.round((v - min) / step) * step + min;
            v = Math.max(min, Math.min(max, v));
            set.accept(v);
        }

        @Override
        boolean click(double mx, double my) {
            dragging = true;
            setFromMouse(mx);
            return true;
        }

        @Override
        void drag(double mx) { setFromMouse(mx); }

        @Override
        void release() { dragging = false; }

        @Override
        boolean scroll(double amt) {
            apply(get.get() + (float) Math.signum(amt) * step);
            return true;
        }
    }

    static final class Toggle extends Ctl {
        final String label;
        final Supplier<Boolean> get;
        final Consumer<Boolean> set;
        float k = -1;

        Toggle(int x, int y, int w, String label, Supplier<Boolean> get, Consumer<Boolean> set) {
            super(x, y, w, 20);
            this.label = label;
            this.get = get;
            this.set = set;
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            anim(in(mx, my), dt);
            LyricsConfig.Theme th = Ui.th();
            float goal = get.get() ? 1f : 0f;
            if (k < 0) k = goal;
            k += (goal - k) * Math.min(1f, dt * 12f);
            g.drawString(f, label, x, y + 6, Ui.argb(1f, Ui.mix(0xB4B4C8, 0xFFFFFF, hov)), false);
            int sx = x + w - 30, sy = y + 3;
            Ui.rrect(g, sx, sy, 28, 14, 7, Ui.argb(1f, Ui.mix(0x3A3A4C, th.b(), k)));
            Ui.rrect(g, sx + 2 + Math.round(k * 14), sy + 2, 10, 10, 5, 0xFFFFFFFF);
        }

        @Override
        boolean click(double mx, double my) {
            set.accept(!get.get());
            return true;
        }
    }

    static final class Segmented extends Ctl {
        final String label;
        final String[] opts;
        final Supplier<Integer> get;
        final Consumer<Integer> set;

        Segmented(int x, int y, int w, String label, String[] opts, Supplier<Integer> get, Consumer<Integer> set) {
            super(x, y, w, 38);
            this.label = label;
            this.opts = opts;
            this.get = get;
            this.set = set;
        }

        private int pillW() {
            return (w - 4 * (opts.length - 1)) / opts.length;
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            LyricsConfig.Theme th = Ui.th();
            g.drawString(f, label, x, y, 0xFFB4B4C8, false);
            int pw = pillW();
            for (int i = 0; i < opts.length; i++) {
                int px = x + i * (pw + 4), py = y + 14;
                boolean hot = mx >= px && mx < px + pw && my >= py && my < py + 20;
                if (i == get.get()) {
                    Ui.rrect(g, px, py, pw, 20, 10, Ui.argb(0.95f, Ui.mix(th.a(), th.b(), 0.5f)));
                    g.drawString(f, opts[i], px + (pw - f.width(opts[i])) / 2, py + 6, 0xFF0B0B14, false);
                } else {
                    Ui.rrect(g, px, py, pw, 20, 10, Ui.argb(hot ? 0.2f : 0.1f, 0xFFFFFF));
                    g.drawString(f, opts[i], px + (pw - f.width(opts[i])) / 2, py + 6, 0xFFB4B4C8, false);
                }
            }
        }

        @Override
        boolean click(double mx, double my) {
            int pw = pillW();
            for (int i = 0; i < opts.length; i++) {
                int px = x + i * (pw + 4);
                if (mx >= px && mx < px + pw && my >= y + 14 && my < y + 34) {
                    set.accept(i);
                    return true;
                }
            }
            return false;
        }
    }

    static final class Button extends Ctl {
        final String label;
        final Runnable action;

        Button(int x, int y, int w, String label, Runnable action) {
            super(x, y, w, 22);
            this.label = label;
            this.action = action;
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            anim(in(mx, my), dt);
            LyricsConfig.Theme th = Ui.th();
            Ui.rrect(g, x, y, w, h, 11, Ui.argb(1f, Ui.mix(0x2A2A3C, Ui.mix(th.a(), th.b(), 0.5f), hov * 0.85f)));
            int col = hov > 0.5f ? 0xFF0B0B14 : 0xFFE8E8F4;
            g.drawString(f, label, x + (w - f.width(label)) / 2, y + 7, col, false);
        }

        @Override
        boolean click(double mx, double my) {
            action.run();
            return true;
        }
    }

    final class ThemeRow extends Ctl {
        ThemeRow(int x, int y, int w) {
            super(x, y, w, 46);
        }

        private int d() { return 24; }

        private int gap() {
            return (w - LyricsConfig.THEMES.length * d()) / (LyricsConfig.THEMES.length - 1);
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            LyricsConfig.Theme cur = Ui.th();
            g.drawString(f, "Тема", x, y, 0xFFB4B4C8, false);
            g.drawString(f, cur.name(), x + w - f.width(cur.name()), y, Ui.argb(1f, cur.b()), false);
            for (int i = 0; i < LyricsConfig.THEMES.length; i++) {
                LyricsConfig.Theme t = LyricsConfig.THEMES[i];
                int sx = x + i * (d() + gap()), sy = y + 16;
                if (i == cfg.theme) {
                    Ui.rrect(g, sx - 3, sy - 3, d() + 6, d() + 6, (d() + 6) / 2, 0xFFFFFFFF);
                    Ui.rrect(g, sx - 1, sy - 1, d() + 2, d() + 2, (d() + 2) / 2, 0xFF0E0E16);
                }
                Ui.circleGrad(g, sx, sy, d(), t.a(), t.b());
            }
        }

        @Override
        boolean click(double mx, double my) {
            for (int i = 0; i < LyricsConfig.THEMES.length; i++) {
                int sx = x + i * (d() + gap());
                if (mx >= sx - 2 && mx < sx + d() + 2 && my >= y + 14 && my < y + 16 + d() + 2) {
                    cfg.theme = i;
                    return true;
                }
            }
            return false;
        }
    }

    static final class Info extends Ctl {
        Info(int x, int y, int w) {
            super(x, y, w, 48);
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            List<String> lines = new ArrayList<>();
            if (!YandexLyricsMod.WATCHER.isWindows()) {
                lines.add("Нужен Windows: плеер читается через SMTC");
            } else {
                List<String> apps = YandexLyricsMod.WATCHER.debugApps();
                lines.add("Найдено плееров: " + apps.size());
                for (int i = 0; i < Math.min(3, apps.size()); i++) lines.add("• " + apps.get(i));
            }
            int yy = y;
            for (String s : lines) {
                g.drawString(f, f.plainSubstrByWidth(s, w), x, yy, 0xFF7C7C94, false);
                yy += 11;
            }
        }
    }
}
