package dev.lyrics.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lyrics.LyricsConfig;
import dev.lyrics.YandexLyricsMod;
import dev.lyrics.gui.Ui;
import dev.lyrics.lyrics.LyricsService;
import dev.lyrics.media.MediaWatcher;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Draws the lyrics as a billboard in the world. */
public final class LyricsRenderer {
    private static final float PANEL_W = 290f;
    private static final float TEXT_W = 250f;
    private static final String[] DEMO_TEXT = {
            "♪  Здесь будет текст песен", "Строки плавно плывут в воздухе", "Меняй размер и расстояние",
            "Выбирай тему под настроение", "Подсветка идёт за голосом", "Всё настраивается на лету",
            "End — закрыть настройки"
    };
    private static final List<LyricsService.Line> DEMO = new ArrayList<>();
    private static final long DEMO_STEP = 3000;
    private static final long DEMO_TOTAL = DEMO_TEXT.length * DEMO_STEP;

    static {
        for (int i = 0; i < DEMO_TEXT.length; i++) DEMO.add(new LyricsService.Line(i * DEMO_STEP, DEMO_TEXT[i]));
    }

    private static boolean demo;
    private static float yaw;
    private static boolean yawInit;
    private static long lastN;
    private static Vec3 pinAnchor;
    private static Vec3 lastAnchor;
    private static float pinYaw;
    private static float dispPos;
    private static float vis;
    private static List<LyricsService.Line> lastLines;

    // кадр, который рисуют и мировой, и экранный (HUD) режимы
    private static boolean hudActive;
    private static String fTitle, fArtist = "";
    private static long fPos, fDur, fP;
    private static List<LyricsService.Line> fLines = List.of();
    private static boolean fReady, fDemo;
    private static int fIdx;
    private static float fDisp, fGa;
    private static LyricsService.Status fSt = LyricsService.Status.IDLE;

    private LyricsRenderer() {}

    public static void init() {
        WorldRenderEvents.END_MAIN.register(LyricsRenderer::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("yandexlyrics", "hud_lyrics"),
                LyricsRenderer::renderHud);
    }

    public static void setDemo(boolean on) {
        demo = on;
    }

    /** Pin the board where it currently floats. */
    public static void pinHere() {
        pinAnchor = lastAnchor;
        pinYaw = yaw;
    }

    private static Vec3 computeAnchor(Vec3 cp, float yawDeg, LyricsConfig c) {
        double r = Math.toRadians(yawDeg);
        double fx = -Math.sin(r), fz = Math.cos(r);
        double rx = -Math.cos(r), rz = -Math.sin(r);
        return new Vec3(cp.x + fx * c.distance + rx * c.offsetX, cp.y + c.height, cp.z + fz * c.distance + rz * c.offsetX);
    }

    private static void render(WorldRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        hudActive = false;
        if (mc.player == null || mc.options.hideGui) return;
        LyricsConfig cfg = LyricsConfig.get();

        long nn = System.nanoTime();
        float dt = lastN == 0 ? 0.016f : Math.min(0.1f, (nn - lastN) / 1e9f);
        lastN = nn;

        MediaWatcher.Session s = YandexLyricsMod.WATCHER.current();
        boolean useDemo = demo && s == null;
        String title = null, artist = "";
        long pos = 0, dur = 0;
        boolean playing = true;
        List<LyricsService.Line> lines = List.of();
        LyricsService.Status st = LyricsService.Status.IDLE;
        if (useDemo) {
            title = "Lyrics 3D";
            artist = "Demo";
            dur = DEMO_TOTAL;
            pos = System.currentTimeMillis() % DEMO_TOTAL;
            lines = DEMO;
            st = LyricsService.Status.READY;
        } else if (s != null) {
            title = s.title();
            artist = s.artist();
            dur = s.dur();
            pos = s.positionNow();
            playing = s.playing();
            lines = YandexLyricsMod.LYRICS.lines();
            st = YandexLyricsMod.LYRICS.status();
        }

        float target = (cfg.enabled && title != null) ? (playing ? 1f : 0.55f) : 0f;
        vis += (target - vis) * (1f - (float) Math.exp(-dt * 8f));
        if (vis < 0.02f) return;

        int n = lines.size();
        boolean ready = st == LyricsService.Status.READY && n > 0;
        int half = ready ? cfg.lines / 2 : 0;
        long p = useDemo ? pos : pos + cfg.syncMs;
        int idx = ready ? LyricsService.indexAt(lines, p) : -1;
        if (lines != lastLines) {
            dispPos = idx;
            lastLines = lines;
        } else {
            dispPos += (idx - dispPos) * (1f - (float) Math.exp(-dt * 9f));
        }

        // общий кадр для обоих режимов; показывается только выбранный
        fTitle = title;
        fArtist = artist == null ? "" : artist;
        fPos = pos;
        fDur = dur;
        fP = p;
        fLines = lines;
        fReady = ready;
        fDemo = useDemo;
        fIdx = idx;
        fDisp = dispPos;
        fSt = st;
        fGa = vis * cfg.opacity / 100f;
        if (cfg.displayMode == LyricsConfig.MODE_HUD) {
            hudActive = true;
            return;
        }

        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        float ty = cam.yRot();
        if (!yawInit) {
            yaw = ty;
            yawInit = true;
        } else {
            yaw += Mth.wrapDegrees(ty - yaw) * (1f - (float) Math.exp(-dt * cfg.followSpeed));
        }
        Vec3 anchor = computeAnchor(cp, yaw, cfg);
        lastAnchor = anchor;
        float boardYaw = yaw;
        if (cfg.pinned) {
            if (pinAnchor == null) {
                pinAnchor = anchor;
                pinYaw = yaw;
            }
            anchor = pinAnchor;
            boardYaw = pinYaw;
        } else {
            pinAnchor = null;
        }

        PoseStack ps = ctx.matrices();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        Font font = mc.font;
        LyricsConfig.Theme th = Ui.th();
        float ga = vis * cfg.opacity / 100f;

        ps.pushPose();
        ps.translate(anchor.x - cp.x, anchor.y - cp.y, anchor.z - cp.z);
        if (cfg.worldAligned) {
            // Плоскость текста ориентирована в игровом мире: видна с перспективой,
            // а не всегда развёрнута прямо к экрану.
            ps.mulPose(Axis.YP.rotationDegrees(180f - boardYaw));
        } else {
            ps.mulPose(cam.rotation());
        }
        float sc = 0.02f * cfg.scale;
        ps.scale(sc, -sc, sc);

        float step = 14f * cfg.spacing;
        float top = -(half * step + 8 + (cfg.showTrack ? 20 : 6));
        float bottom = half * step + 8 + 12;
        float frac = dur > 0 ? Mth.clamp(pos / (float) dur, 0f, 1f) : 0f;

        // ---- panel + progress bar
        {
            VertexConsumer vc = buf.getBuffer(RenderTypes.textBackgroundSeeThrough());
            Matrix4f pm = ps.last().pose();
            if (cfg.panel) {
                roundedRect(vc, pm, -PANEL_W / 2, top, PANEL_W / 2, bottom, 9f, Ui.argb(0.58f * ga, 0x0B0B14));
            }
            if (cfg.showTrack && dur > 0) {
                float bx1 = -PANEL_W / 2 + 16, bx2 = PANEL_W / 2 - 16, by = bottom - 8;
                quad(vc, pm, bx1, by, bx2, by + 1.3f, Ui.argb(0.16f * ga, 0xFFFFFF), Ui.argb(0.16f * ga, 0xFFFFFF));
                float fx = bx1 + (bx2 - bx1) * frac;
                if (fx > bx1 + 0.5f) {
                    float t = frac;
                    quad(vc, pm, bx1, by, fx, by + 1.3f, Ui.argb(0.95f * ga, th.a()),
                            Ui.argb(0.95f * ga, Ui.mix(th.a(), th.b(), t)));
                }
            }
            buf.endBatch(RenderTypes.textBackgroundSeeThrough());
        }

        // ---- text
        if (cfg.showTrack && title != null) {
            String t = "♪ " + (artist.isBlank() ? "" : artist + " — ") + title;
            text(font, buf, ps, Ui.gradient(t, th.a(), th.b()), top + 10, 0.72f, TEXT_W, Ui.argb(ga, 0xFFFFFF), 0, 0);
        }

        if (ready) {
            int j0 = Math.max(0, (int) Math.floor(dispPos) - half - 1);
            int j1 = Math.min(n - 1, (int) Math.ceil(dispPos) + half + 1);
            for (int j = j0; j <= j1; j++) {
                if (j == idx) continue;
                float d = j - dispPos, ad = Math.abs(d);
                if (ad > half + 0.75f) continue;
                float fade = Mth.clamp(1f - ad / (half + 1f), 0f, 1f);
                float e = Mth.clamp(1f - ad, 0f, 1f);
                float a = ga * (float) Math.pow(fade, 1.3);
                if (a < 0.03f) continue;
                Component c = Ui.t(lines.get(j).text());
                float ls = 1f + 0.4f * e;
                if (!cfg.panel) text(font, buf, ps, c, d * step, ls, TEXT_W, Ui.argb(a * 0.7f, 0x000000), 1f, 1f);
                text(font, buf, ps, c, d * step, ls, TEXT_W, Ui.argb(a, 0xCFCFDC), 0, 0);
            }
            if (idx >= 0) {
                String txt = lines.get(idx).text();
                float d = idx - dispPos;
                float e = Mth.clamp(1f - Math.abs(d), 0f, 1f);
                float ls = 1f + 0.4f * e;
                float a = ga * (0.6f + 0.4f * e);
                long t0 = lines.get(idx).t();
                long t1 = idx + 1 < n ? lines.get(idx + 1).t() : t0 + 4000;
                long span = Math.min(t1 - t0, Math.max(1800L, txt.length() * 95L));
                float f = Mth.clamp((p - t0) / (float) Math.max(1, span), 0f, 1f);
                float y = d * step;
                Component plain = Ui.t(txt);
                int[][] offs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
                for (int[] o : offs) {
                    text(font, buf, ps, plain, y, ls, TEXT_W, Ui.argb(a * 0.22f, th.a()), o[0] * 1.4f, o[1] * 1.4f);
                }
                if (!cfg.panel) text(font, buf, ps, plain, y, ls, TEXT_W, Ui.argb(a * 0.7f, 0x000000), 1f, 1f);
                Component main = cfg.karaoke
                        ? Ui.karaoke(txt, f, th.a(), th.b(), 0xFFFFFF)
                        : Ui.gradient(txt, th.a(), th.b());
                text(font, buf, ps, main, y, ls, TEXT_W, Ui.argb(a, 0xFFFFFF), 0, 0);
            }
        } else if (!useDemo) {
            String msg = null;
            float a = ga;
            if (st == LyricsService.Status.LOADING) {
                msg = "Ищу текст…";
                a *= 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 250.0);
            } else if (st == LyricsService.Status.MISSING) {
                msg = "Текст не найден";
                a *= 0.8f;
            }
            if (msg != null) text(font, buf, ps, Ui.gradient(msg, th.a(), th.b()), 0, 1f, TEXT_W, Ui.argb(a, 0xFFFFFF), 0, 0);
        }

        buf.endBatch();
        ps.popPose();
    }

    private static final int LIGHT = LightTexture.FULL_BRIGHT;

    private static void text(Font font, MultiBufferSource buf, PoseStack ps, Component t, float y,
                             float scale, float maxW, int color, float dx, float dy) {
        float w = font.width(t);
        if (w <= 0) return;
        float s = scale;
        if (w * s > maxW) s = maxW / w;
        ps.pushPose();
        ps.translate(0, y, 0);
        ps.scale(s, s, 1f);
        font.drawInBatch(t, -w / 2f + dx, -4f + dy, color, false, ps.last().pose(), buf,
                Font.DisplayMode.SEE_THROUGH, 0, LIGHT);
        ps.popPose();
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, int cl, int cr) {
        vc.addVertex(m, x1, y1, 0).setColor(cl).setLight(LIGHT);
        vc.addVertex(m, x1, y2, 0).setColor(cl).setLight(LIGHT);
        vc.addVertex(m, x2, y2, 0).setColor(cr).setLight(LIGHT);
        vc.addVertex(m, x2, y1, 0).setColor(cr).setLight(LIGHT);
    }

    /** Скруглённый прямоугольник: боковые полосы повторяют дугу окружности. */
    private static void roundedRect(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, float r, int c) {
        r = Math.min(r, Math.min(x2 - x1, y2 - y1) / 2f);
        quad(vc, m, x1, y1 + r, x2, y2 - r, c, c);
        int n = 8;
        for (int i = 0; i < n; i++) {
            float t0 = i / (float) n, t1 = (i + 1) / (float) n;
            float dy0 = r * (1f - t0), dy1 = r * (1f - t1);
            float mid = (dy0 + dy1) / 2f;
            float inset = r - (float) Math.sqrt(Math.max(0f, r * r - mid * mid));
            quad(vc, m, x1 + inset, y1 + t0 * r, x2 - inset, y1 + t1 * r, c, c);
            quad(vc, m, x1 + inset, y2 - t1 * r, x2 - inset, y2 - t0 * r, c, c);
        }
    }

    // ------------------------------------------------------------------ HUD (на экране)

    private static void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!hudActive) return;
        LyricsConfig cfg = LyricsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float ga = fGa;
        if (ga < 0.02f) return;
        LyricsConfig.Theme th = Ui.th();

        int sw = g.guiWidth(), sh = g.guiHeight();
        float sc = cfg.scale * 1.25f;
        float step = 14f * cfg.spacing * sc;
        int half = fReady ? cfg.lines / 2 : 0;
        float panelW = Math.min(sw - 20f, 330f * sc);
        float maxW = panelW - 28f;
        float cy = sh * cfg.hudY;
        float top = cy - (half * step + 12f * sc + (cfg.showTrack ? 14f * sc : 0f));
        float bottom = cy + half * step + 14f * sc + (cfg.showTrack && fDur > 0 ? 8f * sc : 0f);

        if (cfg.panel) {
            Ui.rrect(g, Math.round(sw / 2f - panelW / 2f), Math.round(top), Math.round(panelW),
                    Math.round(bottom - top), Math.round(14f * sc), Ui.argb(0.58f * ga, 0x0C0C0E));
        }
        if (cfg.showTrack && fTitle != null) {
            String t = "♪ " + (fArtist.isBlank() ? "" : fArtist + " — ") + fTitle;
            hudText(g, font, Ui.gradient(t, th.a(), th.b()), sw / 2f, top + 10f * sc, 0.8f * sc, maxW,
                    Ui.argb(ga, 0xFFFFFF), false);
        }
        if (cfg.showTrack && fDur > 0) {
            int bw = Math.round(panelW - 36f);
            int bx = Math.round(sw / 2f - bw / 2f), by = Math.round(bottom - 9f * sc);
            Ui.rrect(g, bx, by, bw, 3, 1, Ui.argb(0.18f * ga, 0xFFFFFF));
            int fw = Math.round(bw * Mth.clamp(fPos / (float) fDur, 0f, 1f));
            if (fw > 0) Ui.pillGrad(g, bx, by, Math.max(3, fw), 3, th.a(), th.b(), 0.95f * ga);
        }

        List<LyricsService.Line> lines = fLines;
        int n = lines.size();
        if (fReady) {
            int j0 = Math.max(0, (int) Math.floor(fDisp) - half - 1);
            int j1 = Math.min(n - 1, (int) Math.ceil(fDisp) + half + 1);
            for (int j = j0; j <= j1; j++) {
                float d = j - fDisp, ad = Math.abs(d);
                if (ad > half + 0.75f) continue;
                float fade = Mth.clamp(1f - ad / (half + 1f), 0f, 1f);
                float e = Mth.clamp(1f - ad, 0f, 1f);
                float a = ga * (float) Math.pow(fade, 1.3);
                if (a < 0.03f) continue;
                float ls = (1f + 0.3f * e) * sc;
                float y = cy + d * step;
                if (j == fIdx) {
                    String txt = lines.get(j).text();
                    long t0 = lines.get(j).t();
                    long t1 = j + 1 < n ? lines.get(j + 1).t() : t0 + 4000;
                    long span = Math.min(t1 - t0, Math.max(1800L, txt.length() * 95L));
                    float f = Mth.clamp((fP - t0) / (float) Math.max(1, span), 0f, 1f);
                    Component main = cfg.karaoke
                            ? Ui.karaoke(txt, f, th.a(), th.b(), 0xFFFFFF)
                            : Ui.gradient(txt, th.a(), th.b());
                    hudText(g, font, main, sw / 2f, y, ls, maxW, Ui.argb(ga * (0.6f + 0.4f * e), 0xFFFFFF), !cfg.panel);
                } else {
                    hudText(g, font, Ui.t(lines.get(j).text()), sw / 2f, y, ls, maxW, Ui.argb(a, 0xCFCFDC), !cfg.panel);
                }
            }
        } else if (!fDemo) {
            String msg = null;
            float a = ga;
            if (fSt == LyricsService.Status.LOADING) {
                msg = "Ищу текст…";
                a *= 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 250.0);
            } else if (fSt == LyricsService.Status.MISSING) {
                msg = "Текст не найден";
                a *= 0.8f;
            }
            if (msg != null) hudText(g, font, Ui.gradient(msg, th.a(), th.b()), sw / 2f, cy, sc, maxW,
                    Ui.argb(a, 0xFFFFFF), false);
        }
    }

    private static void hudText(GuiGraphics g, Font font, Component t, float cx, float cy, float scale,
                                float maxW, int color, boolean shadow) {
        float w = font.width(t);
        if (w <= 0) return;
        float s = scale;
        if (w * s > maxW) s = maxW / w;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(s, s);
        g.drawString(font, t, Math.round(-w / 2f), -4, color, shadow);
        g.pose().popMatrix();
    }
}
