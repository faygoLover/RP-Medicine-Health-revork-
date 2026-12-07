package faygolover.rpmedicine.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Organ;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Рисует спрайты атласа тела ({@link BodySprites}) одной пачкой: белые слои красятся цветом вершин. Поле рисунка
 * 120×210, правая рука и нога — отражение левых.
 */
public final class BodyPainter {
    private static final ResourceLocation ATLAS = new ResourceLocation(RpMedicine.MODID, "textures/gui/body.png");
    private static final int[] TINT = {0x8B969B, 0xD8C650, 0xE58E36, 0xDD4034, 0xB3201C, 0x6A6A6A};
    private static final List<List<String>> SEGMENTS = new ArrayList<>();

    static {
        for (BodyPart p : BodyPart.VALUES) SEGMENTS.add(switch (p) {
            case HEAD -> List.of("head", "neck");
            case CHEST -> List.of("chest");
            case ABDOMEN -> List.of("belly", "gut", "pelvis");
            default -> List.of(p.id.substring(p.id.indexOf('_') + 1));
        });
    }

    private final Matrix4f pose;
    private final float x, y, scale;
    private final BufferBuilder buf = Tesselator.getInstance().getBuilder();

    /** @param scale точек интерфейса на единицу поля */
    public BodyPainter(GuiGraphics g, float x, float y, float scale) {
        g.flush();
        this.pose = g.pose().last().pose();
        this.x = x;
        this.y = y;
        this.scale = scale;
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
    }

    /** Цвет части 0–5: серый — здорова или неизвестно. */
    public static int tint(int c) {
        return TINT[Math.max(0, Math.min(TINT.length - 1, c))];
    }

    static int lighter(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return (r + 255) / 2 << 16 | (g + 255) / 2 << 8 | (b + 255) / 2;
    }

    /** Нарисованные участки части: у живота их три, у головы два. */
    public static List<String> segments(BodyPart p) {
        return SEGMENTS.get(p.ordinal());
    }

    private static boolean mirrored(BodyPart p) {
        return p.side == BodyPart.Side.RIGHT;
    }

    /** Середина части на поле. */
    public static float[] center(BodyPart p) {
        float[] c = BodySprites.CENTERS.get(p == BodyPart.ABDOMEN ? "gut" : segments(p).get(0));
        return new float[]{mirrored(p) ? 120 - c[0] : c[0], c[1]};
    }

    /** Слой участка части: {@code fill_}, {@code line_}, {@code bone_}… Нет такого спрайта — ничего. */
    public void segment(String layer, BodyPart p, String seg, int rgb, float alpha) {
        BodySprites.Sprite s = BodySprites.ALL.get(layer + seg);
        if (s == null) return;
        float w = s.w() / s.scale(), h = s.h() / s.scale();
        boolean flip = mirrored(p);
        quad(s, flip ? 120 - s.x() - w : s.x(), s.y(), w, h, flip, rgb, alpha);
    }

    /** Отметка с серединой в точке поля. */
    public void mark(String name, float cx, float cy, float k, int rgb, float alpha) {
        BodySprites.Sprite s = BodySprites.ALL.get("mark_" + name);
        if (s != null) quad(s, cx + s.x() * k, cy + s.y() * k, s.w() / s.scale() * k, s.h() / s.scale() * k, false, rgb, alpha);
    }

    /** Спрайт на своём месте поля. */
    public void sprite(String name, int rgb, float alpha) {
        BodySprites.Sprite s = BodySprites.ALL.get(name);
        if (s != null) quad(s, s.x(), s.y(), s.w() / s.scale(), s.h() / s.scale(), false, rgb, alpha);
    }

    private void quad(BodySprites.Sprite s, float sx, float sy, float w, float h, boolean flip, int rgb, float alpha) {
        float x0 = x + sx * scale, y0 = y + sy * scale, x1 = x0 + w * scale, y1 = y0 + h * scale;
        float u0 = s.u() / (float) BodySprites.WIDTH, u1 = (s.u() + s.w()) / (float) BodySprites.WIDTH;
        float v0 = s.v() / (float) BodySprites.HEIGHT, v1 = (s.v() + s.h()) / (float) BodySprites.HEIGHT;
        if (flip) {
            float t = u0;
            u0 = u1;
            u1 = t;
        }
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255, a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        buf.vertex(pose, x0, y0, 0).color(r, g, b, a).uv(u0, v0).endVertex();
        buf.vertex(pose, x0, y1, 0).color(r, g, b, a).uv(u0, v1).endVertex();
        buf.vertex(pose, x1, y1, 0).color(r, g, b, a).uv(u1, v1).endVertex();
        buf.vertex(pose, x1, y0, 0).color(r, g, b, a).uv(u1, v0).endVertex();
    }

    /** Вывести всё накопленное. */
    public void end() {
        RenderSystem.setShaderTexture(0, ATLAS);
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.disableBlend();
    }

    /** Часть под точкой поля; в щелях между участками — ближайшая. */
    @Nullable
    public static BodyPart partAt(double px, double py) {
        BodyPart near = null;
        double best = 2.5;
        for (BodyPart p : BodyPart.VALUES) {
            double lx = mirrored(p) ? 120 - px : px;
            for (String seg : segments(p)) {
                float[] o = BodySprites.OUTLINES.get(seg);
                boolean in = false;
                for (int i = 0, j = o.length - 2; i < o.length; j = i, i += 2) {
                    if (o[i + 1] > py != o[j + 1] > py && lx < (o[j] - o[i]) * (py - o[i + 1]) / (o[j + 1] - o[i + 1]) + o[i]) in = !in;
                    double d = distance(lx, py, o[j], o[j + 1], o[i], o[i + 1]);
                    if (d < best) {
                        best = d;
                        near = p;
                    }
                }
                if (in) return p;
            }
        }
        return near;
    }

    /** Порядок проверки органов: мелкие и верхние (сердце, селезёнка) раньше крупных (лёгкие). */
    private static final Organ[] ORGAN_HIT = {Organ.BRAIN, Organ.HEART, Organ.SPLEEN, Organ.LIVER, Organ.KIDNEYS, Organ.INTESTINES, Organ.LUNGS};

    /** Орган под точкой поля 120×210 (для вкладки «Органы»). */
    @Nullable
    public static Organ organAt(double px, double py) {
        for (Organ o : ORGAN_HIT) {
            BodySprites.Sprite s = BodySprites.ALL.get("organ_" + o.id);
            if (s == null) continue;
            float w = s.w() / s.scale(), h = s.h() / s.scale();
            if (px >= s.x() && px < s.x() + w && py >= s.y() && py < s.y() + h) return o;
        }
        return null;
    }

    private static double distance(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay;
        double t = Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / Math.max(1e-6, dx * dx + dy * dy)));
        return Math.hypot(px - ax - t * dx, py - ay - t * dy);
    }
}
