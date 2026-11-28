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
    private static final int PX = 0, PY = 0, PW = 700, PH = 420;
    private static final String[] TABS = {"Внешний вид", "Положение", "Дополнительно"};
    private float uiScale = 1f, uiX, uiY;

    private final LyricsConfig cfg = LyricsConfig.get();
    private final List<Ctl> ctls = new ArrayList<>();
    private final float[] tabHover = new float[3];
    private long lastN;
    private int tab;
    private Ctl active;

    public SettingsScreen() {
        super(Component.literal("Настройки текста песен"));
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
        int x = 278, w = 398, y = 108;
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
                ctls.add(new Toggle(x, y, w, "Перспектива мира (3D)", () -> cfg.worldAligned,
                        v -> cfg.worldAligned = v));
                y += 28;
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
        uiScale = Math.min(1.12f, Math.min((this.width - 24f) / PW, (this.height - 24f) / PH));
        uiScale = Math.max(0.62f, uiScale);
        uiX = (this.width - PW * uiScale) / 2f;
        uiY = (this.height - PH * uiScale) / 2f;
        int lmx = Math.round((mx - uiX) / uiScale);
        int lmy = Math.round((my - uiY) / uiScale);
        LyricsConfig.Theme th = Ui.th();
        MediaWatcher.Session cur = YandexLyricsMod.WATCHER.current();
        g.pose().pushMatrix();
        g.pose().translate(uiX, uiY);
        g.pose().scale(uiScale, uiScale);

        Ui.rrect(g, 2, 2, PW - 4, PH - 4, 18, 0xD9080810);
        Ui.rrect(g, 3, 3, PW - 6, PH - 6, 17, 0xE812111B);
        Ui.hgrad(g, 22, 3, PW - 44, 2, th.a(), th.b(), 0.95f);

        // Панель воспроизводимой музыки
        Ui.rrect(g, 14, 14, 154, PH - 28, 15, 0xE91A1824);
        g.drawString(font, Ui.gradient("♫  МУЗЫКА", th.a(), th.b()), 27, 27, 0xFFFFFFFF, false);
        Ui.rrect(g, 26, 52, 130, 130, 10, 0xFF282532);
        g.drawString(font, cur == null ? "♫" : "♪", 80, 104, 0xFFFFFFFF, false);
        g.drawString(font, cur == null ? "Нет музыки" : font.plainSubstrByWidth(cur.title(), 122),
                27, 194, 0xFFF4F1FA, false);
        String artist = cur == null ? "Запусти плеер" : (cur.artist().isBlank() ? "Неизвестный исполнитель" : cur.artist());
        g.drawString(font, font.plainSubstrByWidth(artist, 126), 27, 208, 0xFF9994A8, false);
        Ui.rrect(g, 27, 239, 126, 3, 2, 0x55FFFFFF);
        float progress = cur != null && cur.dur() > 0 ? Math.max(0f, Math.min(1f, cur.positionNow() / (float) cur.dur())) : 0f;
        if (progress > 0) Ui.hgrad(g, 27, 239, Math.max(1, Math.round(126 * progress)), 3, th.a(), th.b(), 1f);
        String status = cur == null ? "Ожидание музыки" : (cur.playing() ? "●  Сейчас играет" : "Ⅱ  Пауза");
        g.drawString(font, font.plainSubstrByWidth(status, 118), 34, 296,
                cur != null && cur.playing() ? 0xFF70E6A0 : 0xFFAAA5B8, false);
        g.drawString(font, "Текст песен 3D", 27, 367, 0xFF777184, false);
        g.drawString(font, "Windows • Fabric", 27, 382, 0xFF5F5B6C, false);

        // Навигация
        Ui.rrect(g, 178, 14, 88, PH - 28, 15, 0xA914121D);
        g.drawString(font, "МЕНЮ", 191, 28, 0xFF777184, false);
        String[] icons = {"◈", "⌖", "⚙"};
        for (int i = 0; i < TABS.length; i++) {
            int ty = 52 + i * 48;
            boolean hot = lmx >= 184 && lmx <= 260 && lmy >= ty && lmy <= ty + 38;
            tabHover[i] += (((hot ? 1f : 0f) - tabHover[i]) * Math.min(1f, dt * 14f));
            if (i == tab) Ui.rrect(g, 184, ty, 76, 38, 10, Ui.argb(0.95f, Ui.mix(th.a(), th.b(), 0.45f)));
            else if (hot) Ui.rrect(g, 184, ty, 76, 38, 10, 0x22FFFFFF);
            int color = i == tab ? 0xFF111019 : 0xFFB8B3C5;
            g.drawString(font, icons[i], 194, ty + 12, color, false);
            g.drawString(font, TABS[i], 211, ty + 13, color, false);
        }

        // Область настроек
        Ui.rrect(g, 276, 14, 410, PH - 28, 15, 0xD91B1925);
        g.drawString(font, "НАСТРОЙКИ", 294, 27, 0xFF8A8499, false);
        g.drawString(font, TABS[tab], 294, 47, 0xFFF5F2FA, true);
        String sub = tab == 0 ? "Настрой внешний вид текста в игровом мире"
                : tab == 1 ? "Выбери, где и как располагаются строки"
                : "Дополнительные параметры и синхронизация";
        g.drawString(font, sub, 294, 64, 0xFF898397, false);
        Ui.rrect(g, 294, 88, 374, 1, 1, 0x28FFFFFF);
        for (Ctl c : ctls) c.render(g, font, lmx, lmy, dt);
        g.drawString(font, "END  Закрыть", 294, 389, 0xFF777184, false);
        g.drawString(font, "HOME  Текст", 425, 389, 0xFF777184, false);
        g.drawString(font, "INSERT  Закрепить", 548, 389, 0xFF777184, false);
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int btn = event.button();
        double lx = (mx - uiX) / uiScale;
        double ly = (my - uiY) / uiScale;
        if (btn == 0) {
            for (int i = 0; i < 3; i++) {
                int ty = 52 + i * 48;
                if (lx >= 184 && lx <= 260 && ly >= ty && ly <= ty + 38) {
                    if (tab != i) {
                        tab = i;
                        build();
                    }
                    return true;
                }
            }
            for (Ctl c : new ArrayList<>(ctls)) {
                if (c.in(lx, ly) && c.click(lx, ly)) {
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
            active.drag((mx - uiX) / uiScale);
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
        double lx = (mx - uiX) / uiScale;
        double ly = (my - uiY) / uiScale;
        for (Ctl c : ctls) {
            if (c.in(lx, ly) && c.scroll(vy)) {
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
