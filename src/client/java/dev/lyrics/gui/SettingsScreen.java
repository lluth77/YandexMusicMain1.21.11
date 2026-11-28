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
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Округлое серо-чёрное меню настроек (клавиша End). Мир за ним остаётся живым предпросмотром. */
public class SettingsScreen extends Screen {
    private static final int PW = 760, PH = 440;
    private static final String[] TABS = {"Внешний вид", "Положение", "Дополнительно"};

    // палитра: серо-чёрная, акцент берётся из выбранной темы
    private static final int BG = 0xF20C0C0E;
    private static final int P_LEFT = 0xFF161618;
    private static final int P_NAV = 0xFF131315;
    private static final int P_SET = 0xFF1A1A1D;
    private static final int TRACK = 0xFF36363C;
    private static final int TXT = 0xFFEDEDF1;
    private static final int SUB = 0xFF9A9AA4;
    private static final int DIM = 0xFF6C6C76;

    // раскладка
    private static final int LX = 14, LW = 172;
    private static final int NX = 196, NW = 140;
    private static final int SX = 346, SW = 400;
    private static final int CX = 366, CW = 360;

    private float uiScale = 1f, uiX, uiY;
    private final LyricsConfig cfg = LyricsConfig.get();
    private final List<Ctl> ctls = new ArrayList<>();
    private final float[] tabHover = new float[3];
    private final float[] btnHover = new float[3];
    private long lastN;
    private int tab;
    private Ctl active;
    private boolean seeking;

    private float openAnim = 0f;
    private float tabAnim = 1f;
    private float navY = Float.NaN;
    private float coverFade = 0f;
    private String coverKey = "";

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
        // без затемнения: мир — живой предпросмотр
    }

    // ------------------------------------------------------------------ layout

    private void build() {
        ctls.clear();
        int x = CX, w = CW, y = 104;
        switch (tab) {
            case 0 -> {
                ctls.add(new ThemeRow(x, y, w));
                y += 86;
                ctls.add(slider(x, y, w, "Прозрачность", 10, 100, 5, () -> (float) cfg.opacity,
                        v -> cfg.opacity = Math.round(v), v -> Math.round(v) + "%"));
                y += 32;
                ctls.add(slider(x, y, w, "Размер", 0.3f, 2.5f, 0.05f, () -> cfg.scale,
                        v -> cfg.scale = v, v -> String.format(Locale.ROOT, "%.2f×", v)));
                y += 32;
                ctls.add(slider(x, y, w, "Строк на экране", 1, 9, 2, () -> (float) cfg.lines,
                        v -> cfg.lines = Math.round(v), v -> String.valueOf(Math.round(v))));
                y += 32;
                ctls.add(slider(x, y, w, "Интервал между строками", 0.8f, 1.8f, 0.05f, () -> cfg.spacing,
                        v -> cfg.spacing = v, v -> String.format(Locale.ROOT, "%.2f", v)));
                y += 34;
                ctls.add(new Toggle(x, y, w, "Подсветка по словам (караоке)", () -> cfg.karaoke, v -> cfg.karaoke = v));
                y += 28;
                ctls.add(new Toggle(x, y, w, "Тёмная подложка", () -> cfg.panel, v -> cfg.panel = v));
            }
            case 1 -> {
                ctls.add(new Segmented(x, y, w, "Где показывать текст",
                        new String[]{"В мире (3D)", "На экране"},
                        () -> cfg.displayMode, i -> {
                            cfg.displayMode = i;
                            build();
                        }));
                y += 48;
                if (cfg.displayMode == LyricsConfig.MODE_WORLD) {
                    ctls.add(new Segmented(x, y, w, "Режим",
                            new String[]{"Следует за мной", "Закреплён"},
                            () -> cfg.pinned ? 1 : 0, i -> {
                                cfg.pinned = i == 1;
                                if (cfg.pinned) LyricsRenderer.pinHere();
                            }));
                    y += 48;
                    ctls.add(new Toggle(x, y, w, "Перспектива мира (3D)", () -> cfg.worldAligned,
                            v -> cfg.worldAligned = v));
                    y += 30;
                    ctls.add(slider(x, y, w, "Расстояние", 1, 12, 0.25f, () -> cfg.distance,
                            v -> cfg.distance = v, v -> String.format(Locale.ROOT, "%.2f м", v)));
                    y += 32;
                    ctls.add(slider(x, y, w, "Высота", -2, 3, 0.05f, () -> cfg.height,
                            v -> cfg.height = v, v -> String.format(Locale.ROOT, "%+.2f м", v)));
                    y += 32;
                    ctls.add(slider(x, y, w, "Сдвиг вбок", -6, 6, 0.1f, () -> cfg.offsetX,
                            v -> cfg.offsetX = v, v -> String.format(Locale.ROOT, "%+.1f м", v)));
                    y += 32;
                    ctls.add(slider(x, y, w, "Скорость следования", 1, 30, 1, () -> cfg.followSpeed,
                            v -> cfg.followSpeed = v, v -> String.valueOf(Math.round(v))));
                    y += 36;
                    ctls.add(new Button(x, y, w, "Закрепить здесь и сейчас", () -> {
                        cfg.pinned = true;
                        LyricsRenderer.pinHere();
                        build();
                    }));
                } else {
                    ctls.add(slider(x, y, w, "Высота на экране", 0.1f, 0.95f, 0.01f, () -> cfg.hudY,
                            v -> cfg.hudY = v, v -> Math.round(v * 100) + "%"));
                    y += 36;
                    ctls.add(new Note(x, y, w, "Строки рисуются поверх экрана, а мировой текст скрыт.\n"
                            + "Размер, тема и число строк берутся из «Внешнего вида»."));
                }
            }
            default -> {
                ctls.add(new Toggle(x, y, w, "Показывать название трека", () -> cfg.showTrack, v -> cfg.showTrack = v));
                y += 28;
                ctls.add(new Toggle(x, y, w, "Только Яндекс Музыка", () -> cfg.onlyYandex, v -> cfg.onlyYandex = v));
                y += 34;
                ctls.add(slider(x, y, w, "Синхронизация текста", -3000, 3000, 50, () -> (float) cfg.syncMs,
                        v -> cfg.syncMs = Math.round(v), v -> String.format(Locale.ROOT, "%+d мс", Math.round(v))));
                y += 40;
                ctls.add(new Info(x, y, w));
                y += 58;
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

    private void switchTab(int i) {
        if (tab == i) return;
        tab = i;
        tabAnim = 0f;
        build();
    }

    // ------------------------------------------------------------------ render

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        long n = System.nanoTime();
        float dt = lastN == 0 ? 0.016f : Math.min(0.1f, (n - lastN) / 1e9f);
        lastN = n;
        openAnim = Math.min(1f, openAnim + dt * 4.5f);
        tabAnim = Math.min(1f, tabAnim + dt * 5.5f);
        float oe = Ui.ease(openAnim);

        float base = Math.min(1.12f, Math.min((this.width - 24f) / PW, (this.height - 24f) / PH));
        base = Math.max(0.62f, base);
        uiScale = base * (0.94f + 0.06f * oe);
        uiX = (this.width - PW * uiScale) / 2f;
        uiY = (this.height - PH * uiScale) / 2f + (1f - oe) * 10f;
        int lmx = Math.round((mx - uiX) / uiScale);
        int lmy = Math.round((my - uiY) / uiScale);
        LyricsConfig.Theme th = Ui.th();
        int acc = Ui.mix(th.a(), th.b(), 0.5f);
        MediaWatcher.Session cur = YandexLyricsMod.WATCHER.current();

        g.pose().pushMatrix();
        g.pose().translate(uiX, uiY);
        g.pose().scale(uiScale, uiScale);

        // корпус
        Ui.rrect(g, 0, 0, PW, PH, 30, Ui.fade(0xFF000000, 0.55f * oe));
        Ui.rrect(g, 2, 2, PW - 4, PH - 4, 28, Ui.fade(BG, oe));
        Ui.pillGrad(g, 40, 3, PW - 80, 2, th.a(), th.b(), 0.9f * oe);

        renderMusic(g, cur, th, acc, lmx, lmy, dt);
        renderNav(g, th, acc, lmx, lmy, dt);
        renderSettings(g, lmx, lmy, dt);

        g.pose().popMatrix();
    }

    private void renderMusic(GuiGraphics g, MediaWatcher.Session cur, LyricsConfig.Theme th, int acc,
                             int lmx, int lmy, float dt) {
        Ui.rrect(g, LX, 14, LW, PH - 28, 24, P_LEFT);
        Ui.circle(g, LX + 22, 32, 4, Ui.argb(1f, acc));
        Ui.text(g, font, "МУЗЫКА", LX + 34, 27, Ui.argb(1f, th.b()));

        // обложка
        int cx0 = LX + 16, cy0 = 52, cs = 140;
        Identifier tex = YandexLyricsMod.WATCHER.isWindows() ? CoverArt.get(YandexLyricsMod.WATCHER.coverFile(cur)) : null;
        String key = cur == null ? "" : cur.app() + cur.cover();
        if (!key.equals(coverKey)) {
            coverKey = key;
            coverFade = 0f;
        }
        coverFade = Math.min(1f, coverFade + dt * 4f);
        if (tex != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, cx0, cy0, 0f, 0f, cs, cs, 256, 256, 256, 256);
            if (coverFade < 1f) Ui.rrect(g, cx0, cy0, cs, cs, 0, Ui.fade(P_LEFT, 1f - Ui.ease(coverFade)));
            Ui.cornerMask(g, cx0, cy0, cs, cs, 18, P_LEFT);
        } else {
            Ui.rrect(g, cx0, cy0, cs, cs, 18, 0xFF26262B);
            Ui.rrect(g, cx0 + 38, cy0 + 38, 64, 64, 32, Ui.argb(0.18f, acc));
            Ui.textC(g, font, "♪", cx0 + cs / 2, cy0 + cs / 2 - 4, 0xFFFFFFFF);
        }

        // название и исполнитель
        String title = cur == null ? "Нет музыки" : cur.title();
        String artist = cur == null ? "Запусти плеер" : (cur.artist().isBlank() ? "Неизвестный исполнитель" : cur.artist());
        Ui.text(g, font, Ui.fit(font, title, 140), cx0, 204, TXT);
        Ui.text(g, font, Ui.fit(font, artist, 140), cx0, 220, SUB);

        // овальная дорожка
        int bx = cx0, by = 246, bw = 140;
        long dur = cur == null ? 0 : cur.dur();
        long pos = cur == null ? 0 : cur.positionNow();
        float progress = dur > 0 ? Math.max(0f, Math.min(1f, pos / (float) dur)) : 0f;
        boolean barHot = dur > 0 && lmx >= bx - 4 && lmx <= bx + bw + 4 && lmy >= by - 6 && lmy <= by + 12;
        Ui.rrect(g, bx, by, bw, 6, 3, TRACK);
        int fw = Math.round(bw * progress);
        if (fw > 0) Ui.pillGrad(g, bx, by, Math.max(6, fw), 6, th.a(), th.b(), 1f);
        if (dur > 0 && (barHot || seeking)) {
            int kx = bx + Math.max(0, Math.min(bw, fw));
            Ui.circle(g, kx, by + 3, 6, 0xFFFFFFFF);
        }
        Ui.text(g, font, fmtTime(pos), bx, by + 12, DIM);
        Ui.textR(g, font, fmtTime(dur), bx + bw, by + 12, DIM);

        // кнопки: назад / пауза-плей / вперёд
        int ry = 306;
        int[] cxs = {LX + 46, LX + LW / 2, LX + LW - 46};
        int[] rad = {16, 22, 16};
        for (int i = 0; i < 3; i++) {
            boolean hot = lmx >= cxs[i] - rad[i] && lmx <= cxs[i] + rad[i] && lmy >= ry - rad[i] && lmy <= ry + rad[i];
            btnHover[i] += ((hot ? 1f : 0f) - btnHover[i]) * Math.min(1f, dt * 14f);
            int r = rad[i] + Math.round(btnHover[i] * 1.5f);
            if (i == 1) {
                Ui.circleGrad(g, cxs[i] - r, ry - r, r * 2, th.a(), th.b());
            } else {
                Ui.circle(g, cxs[i], ry, r, Ui.argb(1f, Ui.mix(0x2A2A30, 0x45454D, btnHover[i])));
            }
        }
        int icon = 0xFFEDEDF1;
        Ui.iconSkip(g, cxs[0], ry, 11, -1, icon);
        Ui.iconSkip(g, cxs[2], ry, 11, 1, icon);
        boolean playing = cur != null && cur.playing();
        int dark = 0xFF111114;
        if (playing) Ui.iconPause(g, cxs[1], ry, 14, dark);
        else Ui.iconPlay(g, cxs[1], ry, 16, dark);

        String status = cur == null ? "Ожидание музыки" : (playing ? "Сейчас играет" : "Пауза");
        Ui.textC(g, font, status, LX + LW / 2, 342, playing ? Ui.argb(1f, th.b()) : DIM);

        Ui.text(g, font, "Текст песен 3D", cx0, 386, 0xFF7A7A84);
        Ui.text(g, font, "Windows • Fabric", cx0, 402, 0xFF5A5A63);
    }

    private void renderNav(GuiGraphics g, LyricsConfig.Theme th, int acc, int lmx, int lmy, float dt) {
        Ui.rrect(g, NX, 14, NW, PH - 28, 24, P_NAV);
        Ui.text(g, font, "МЕНЮ", NX + 18, 27, DIM);
        float targetY = 52 + tab * 52;
        if (Float.isNaN(navY)) navY = targetY;
        navY += (targetY - navY) * Math.min(1f, dt * 16f);
        Ui.rrect(g, NX + 8, Math.round(navY), NW - 16, 42, 21, Ui.argb(0.96f, acc));
        for (int i = 0; i < TABS.length; i++) {
            int ty = 52 + i * 52;
            boolean hot = lmx >= NX + 8 && lmx <= NX + NW - 8 && lmy >= ty && lmy <= ty + 42;
            tabHover[i] += (((hot ? 1f : 0f) - tabHover[i]) * Math.min(1f, dt * 14f));
            if (i != tab && tabHover[i] > 0.02f) {
                Ui.rrect(g, NX + 8, ty, NW - 16, 42, 21, Ui.argb(0.09f * tabHover[i], 0xFFFFFF));
            }
            float sel = 1f - Math.min(1f, Math.abs(navY - ty) / 52f);
            int color = Ui.mix(0xB4B4BE, 0x111114, sel) | 0xFF000000;
            int dot = Ui.mix(0x5C5C66, 0x111114, sel) | 0xFF000000;
            Ui.circle(g, NX + 25, ty + 21, 3, dot);
            Ui.text(g, font, TABS[i], NX + 36, ty + 17, color);
        }
    }

    private void renderSettings(GuiGraphics g, int lmx, int lmy, float dt) {
        Ui.rrect(g, SX, 14, SW, PH - 28, 24, P_SET);
        Ui.text(g, font, "НАСТРОЙКИ", CX, 27, DIM);
        Ui.text(g, font, TABS[tab], CX, 47, TXT);
        String sub = tab == 0 ? "Настрой внешний вид текста песен"
                : tab == 1 ? "Выбери, где и как показываются строки"
                : "Дополнительные параметры и синхронизация";
        Ui.text(g, font, sub, CX, 64, SUB);
        Ui.rrect(g, CX, 88, CW, 1, 0, 0x22FFFFFF);

        float e = Ui.ease(tabAnim);
        g.pose().pushMatrix();
        g.pose().translate((1f - e) * 18f, 0);
        for (Ctl c : ctls) c.render(g, font, lmx, lmy, dt);
        g.pose().popMatrix();
        if (e < 1f) {
            // плавное проявление страницы вкладки
            g.fill(SX + 4, 94, SX + SW - 4, 384, Ui.fade(P_SET, 1f - e));
        }

        Ui.text(g, font, "END  Закрыть", CX, 398, 0xFF72727C);
        Ui.text(g, font, "HOME  Текст", CX + 112, 398, 0xFF72727C);
        Ui.textR(g, font, "INSERT  Закрепить", CX + CW, 398, 0xFF72727C);
    }

    private static String fmtTime(long ms) {
        long s = Math.max(0, ms) / 1000;
        return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double lx = (event.x() - uiX) / uiScale;
        double ly = (event.y() - uiY) / uiScale;
        if (event.button() == 0) {
            for (int i = 0; i < 3; i++) {
                int ty = 52 + i * 52;
                if (lx >= NX + 8 && lx <= NX + NW - 8 && ly >= ty && ly <= ty + 42) {
                    switchTab(i);
                    return true;
                }
            }
            // плеер
            MediaWatcher.Session cur = YandexLyricsMod.WATCHER.current();
            int ry = 306;
            int[] cxs = {LX + 46, LX + LW / 2, LX + LW - 46};
            int[] rad = {16, 22, 16};
            for (int i = 0; i < 3; i++) {
                if (Math.abs(lx - cxs[i]) <= rad[i] && Math.abs(ly - ry) <= rad[i]) {
                    if (cur != null) {
                        if (i == 0) YandexLyricsMod.WATCHER.previous(cur);
                        else if (i == 1) YandexLyricsMod.WATCHER.playPause(cur);
                        else YandexLyricsMod.WATCHER.next(cur);
                    }
                    return true;
                }
            }
            if (cur != null && cur.dur() > 0 && lx >= LX + 12 && lx <= LX + 160 && ly >= 240 && ly <= 258) {
                seeking = true;
                seekTo(cur, lx);
                return true;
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

    private void seekTo(MediaWatcher.Session cur, double lx) {
        float t = (float) Math.max(0, Math.min(1, (lx - (LX + 16)) / 140.0));
        YandexLyricsMod.WATCHER.seek(cur, Math.round(t * cur.dur()));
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
        if (seeking) {
            seeking = false;
            MediaWatcher.Session cur = YandexLyricsMod.WATCHER.current();
            if (cur != null && cur.dur() > 0) seekTo(cur, (event.x() - uiX) / uiScale);
            return true;
        }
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
        float shown = Float.NaN;

        Slider(int x, int y, int w, String label, float min, float max, float step,
               Supplier<Float> get, Consumer<Float> set, Function<Float, String> fmt) {
            super(x, y, w, 30);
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
            float target = (get.get() - min) / (max - min);
            if (Float.isNaN(shown)) shown = target;
            shown += (target - shown) * Math.min(1f, dt * 20f);
            Ui.text(g, f, label, x, y, Ui.argb(1f, Ui.mix(0xB0B0BA, 0xFFFFFF, hov)));
            Ui.textR(g, f, fmt.apply(get.get()), x + w, y, Ui.argb(1f, th.b()));
            int ty = y + 16;
            Ui.rrect(g, x, ty, w, 6, 3, TRACK);
            int fw = Math.round(w * Math.max(0f, Math.min(1f, shown)));
            if (fw > 0) Ui.pillGrad(g, x, ty, Math.max(6, fw), 6, th.a(), th.b(), 1f);
            int kx = x + Math.max(3, Math.min(w - 3, fw));
            int r = 7 + Math.round(hov * 1.5f);
            Ui.circle(g, kx, ty + 3, r + 1, 0x55000000);
            Ui.circle(g, kx, ty + 3, r, 0xFFFFFFFF);
            Ui.circle(g, kx, ty + 3, 3, Ui.argb(1f, Ui.mix(th.a(), th.b(), 0.6f)));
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
            super(x, y, w, 22);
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
            k += (goal - k) * Math.min(1f, dt * 14f);
            Ui.text(g, f, label, x, y + 7, Ui.argb(1f, Ui.mix(0xB0B0BA, 0xFFFFFF, hov)));
            int sw = 36, sh = 20, sx = x + w - sw, sy = y + 1;
            Ui.rrect(g, sx, sy, sw, sh, sh / 2, Ui.argb(1f, Ui.mix(0x3A3A42, Ui.mix(th.a(), th.b(), 0.5f), k)));
            int kx = sx + 10 + Math.round(k * (sw - 20));
            Ui.circle(g, kx, sy + sh / 2, 8, 0xFFFFFFFF);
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
        float pos = Float.NaN;

        Segmented(int x, int y, int w, String label, String[] opts, Supplier<Integer> get, Consumer<Integer> set) {
            super(x, y, w, 42);
            this.label = label;
            this.opts = opts;
            this.get = get;
            this.set = set;
        }

        private int pillW() {
            return (w - 6 * (opts.length - 1)) / opts.length;
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            LyricsConfig.Theme th = Ui.th();
            Ui.text(g, f, label, x, y, 0xFFB0B0BA);
            int pw = pillW();
            int sel = get.get();
            if (Float.isNaN(pos)) pos = sel;
            pos += (sel - pos) * Math.min(1f, dt * 16f);
            int py = y + 16;
            Ui.rrect(g, x, py, w, 24, 12, 0xFF26262B);
            Ui.rrect(g, x + Math.round(pos * (pw + 6)), py, pw, 24, 12,
                    Ui.argb(1f, Ui.mix(th.a(), th.b(), 0.5f)));
            for (int i = 0; i < opts.length; i++) {
                int px = x + i * (pw + 6);
                float near = 1f - Math.min(1f, Math.abs(pos - i));
                int col = Ui.mix(0xB0B0BA, 0x111114, near) | 0xFF000000;
                Ui.textC(g, f, opts[i], px + pw / 2, py + 8, col);
            }
        }

        @Override
        boolean click(double mx, double my) {
            int pw = pillW();
            for (int i = 0; i < opts.length; i++) {
                int px = x + i * (pw + 6);
                if (mx >= px && mx < px + pw && my >= y + 16 && my < y + 40) {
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
            super(x, y, w, 26);
            this.label = label;
            this.action = action;
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            anim(in(mx, my), dt);
            LyricsConfig.Theme th = Ui.th();
            Ui.rrect(g, x, y, w, h, 13, Ui.argb(1f, Ui.mix(0x2A2A30, Ui.mix(th.a(), th.b(), 0.5f), hov * 0.9f)));
            int col = Ui.mix(0xE8E8F0, 0x111114, hov) | 0xFF000000;
            Ui.textC(g, f, label, x + w / 2, y + 9, col);
        }

        @Override
        boolean click(double mx, double my) {
            action.run();
            return true;
        }
    }

    final class ThemeRow extends Ctl {
        private static final int PER_ROW = 6;

        ThemeRow(int x, int y, int w) {
            super(x, y, w, 80);
        }

        private int d() { return 26; }

        private int gap() {
            return (w - PER_ROW * d()) / (PER_ROW - 1);
        }

        private int sx(int i) { return x + (i % PER_ROW) * (d() + gap()); }

        private int sy(int i) { return y + 18 + (i / PER_ROW) * 32; }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            LyricsConfig.Theme cur = Ui.th();
            Ui.text(g, f, "Тема", x, y, 0xFFB0B0BA);
            Ui.textR(g, f, cur.name(), x + w, y, Ui.argb(1f, cur.b()));
            for (int i = 0; i < LyricsConfig.THEMES.length; i++) {
                LyricsConfig.Theme t = LyricsConfig.THEMES[i];
                int px = sx(i), py = sy(i);
                int c = d() / 2;
                boolean hot = mx >= px && mx < px + d() && my >= py && my < py + d();
                if (i == cfg.theme) {
                    Ui.circle(g, px + c, py + c, c + 4, 0xFFFFFFFF);
                    Ui.circle(g, px + c, py + c, c + 2, P_SET);
                } else if (hot) {
                    Ui.circle(g, px + c, py + c, c + 3, 0x55FFFFFF);
                    Ui.circle(g, px + c, py + c, c + 2, P_SET);
                }
                Ui.circleGrad(g, px, py, d(), t.a(), t.b());
            }
        }

        @Override
        boolean click(double mx, double my) {
            for (int i = 0; i < LyricsConfig.THEMES.length; i++) {
                int px = sx(i), py = sy(i);
                if (mx >= px - 3 && mx < px + d() + 3 && my >= py - 3 && my < py + d() + 3) {
                    cfg.theme = i;
                    return true;
                }
            }
            return false;
        }
    }

    static final class Note extends Ctl {
        final String text;

        Note(int x, int y, int w, String text) {
            super(x, y, w, 40);
            this.text = text;
        }

        @Override
        void render(GuiGraphics g, Font f, int mx, int my, float dt) {
            int yy = y;
            for (String s : text.split("\n")) {
                Ui.text(g, f, Ui.fit(f, s, w), x, yy, 0xFF7C7C88);
                yy += 12;
            }
        }
    }

    static final class Info extends Ctl {
        Info(int x, int y, int w) {
            super(x, y, w, 52);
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
                Ui.text(g, f, Ui.fit(f, s, w), x, yy, 0xFF7C7C88);
                yy += 12;
            }
        }
    }
}
