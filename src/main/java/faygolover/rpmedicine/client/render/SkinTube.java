package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Кусок конечности со скином от одной высоты до другой: развёртка та же, что у ванильного кубика 12 точек высотой. */
final class SkinTube {
    private SkinTube() {}

    /**
     * @param u,v  начало развёртки конечности в скине 64×64
     * @param x,w  левый край и ширина, точек
     * @param a,b  от и до, точек от верха конечности (0–12); у 0 есть крышка, у 12 — подошва
     * @param zero какая высота сейчас в начале координат
     * @param grow отступ наружу
     */
    static void draw(PoseStack pose, VertexConsumer vc, int light, int overlay, int u, int v, float x, int w, int a, int b, int zero, float grow) {
        float x0 = x - grow, x1 = x + w + grow, z0 = -2 - grow, z1 = 2 + grow;
        float y0 = a - zero - (a == 0 ? grow : 0), y1 = b - zero + (b == 12 ? grow : 0);
        int va = v + 4 + a, vb = v + 4 + b;
        PoseStack.Pose p = pose.last();
        quad(p, vc, light, overlay, -1, 0, 0, u, va, u + 4, vb, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(p, vc, light, overlay, 0, 0, -1, u + 4, va, u + 4 + w, vb, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
        quad(p, vc, light, overlay, 1, 0, 0, u + 4 + w, va, u + 8 + w, vb, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
        quad(p, vc, light, overlay, 0, 0, 1, u + 8 + w, va, u + 8 + 2 * w, vb, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        if (a == 0) quad(p, vc, light, overlay, 0, -1, 0, u + 4, v, u + 4 + w, v + 4, x1, y0, z1, x0, y0, z1, x0, y0, z0, x1, y0, z0);
        if (b == 12) quad(p, vc, light, overlay, 0, 1, 0, u + 4 + w, v + 4, u + 4 + 2 * w, v, x1, y1, z0, x0, y1, z0, x0, y1, z1, x1, y1, z1);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, int light, int overlay, float nx, float ny, float nz,
                             float u1, float v1, float u2, float v2, float... c) {
        Matrix4f m = p.pose();
        Matrix3f n = p.normal();
        for (int i = 0; i < 4; i++) {
            vc.vertex(m, c[i * 3] / 16, c[i * 3 + 1] / 16, c[i * 3 + 2] / 16).color(255, 255, 255, 255)
                    .uv((i == 0 || i == 3 ? u2 : u1) / 64, (i < 2 ? v1 : v2) / 64)
                    .overlayCoords(overlay).uv2(light).normal(n, nx, ny, nz).endVertex();
        }
    }
}
