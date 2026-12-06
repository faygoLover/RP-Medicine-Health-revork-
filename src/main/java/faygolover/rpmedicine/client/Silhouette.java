package faygolover.rpmedicine.client;

import faygolover.rpmedicine.core.BodyPart;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

/** Маленькое тело для HUD и пульта ГМа: контуры и цвет, без костей и органов. Правая сторона тела — слева на экране. */
public final class Silhouette {
    private Silhouette() {}

    /** Место под рисунок в клетках; размер клетки в точках задаёт вызывающий. */
    public static final int GRID_W = 16;
    public static final int GRID_H = 30;

    /** Цвет полосы состояния 0–5. */
    public static int color(int c, boolean blink) {
        return switch (c) {
            case 0 -> 0xFF5E8C5A;
            case 1 -> 0xFFC9B84A;
            case 2 -> 0xFFD98634;
            case 3 -> 0xFFC8392E;
            case 5 -> 0xFF4A4A4A;
            default -> blink && (System.currentTimeMillis() / 400) % 2 == 0 ? 0xFF5A0F0F : 0xFF8E1414;
        };
    }

    private static float scale(int unit) {
        return unit * GRID_H / 208f;
    }

    /** Рисует тело; {@code unit} — точек на клетку. */
    public static void draw(GuiGraphics g, int x, int y, int unit, byte[] colors, @Nullable BodyPart selected, @Nullable BodyPart hover) {
        draw(g, x, y, unit, colors, null, selected, hover);
    }

    /** То же со шрамами: {@code scars} по частям 0 — нет, 1 — есть, 2 — от первого порога следов, 3 — от второго (П11). */
    public static void draw(GuiGraphics g, int x, int y, int unit, byte[] colors, @Nullable byte[] scars, @Nullable BodyPart selected, @Nullable BodyPart hover) {
        float s = scale(unit);
        BodyPainter b = new BodyPainter(g, x + unit * GRID_W / 2f - 60 * s, y, s);
        for (BodyPart p : BodyPart.VALUES) {
            int c = colors != null && p.ordinal() < colors.length ? colors[p.ordinal()] : 0;
            boolean blink = c == 4 && (System.currentTimeMillis() / 400) % 2 == 0;
            int rgb = p == selected ? 0xFFFFFF : p == hover ? BodyPainter.lighter(BodyPainter.tint(c)) : blink ? 0x5A0F0F : BodyPainter.tint(c);
            for (String seg : BodyPainter.segments(p)) b.segment("mini_", p, seg, rgb, c == 5 ? 0.3f : c == 0 && p != selected ? 0.75f : 0.95f);
        }
        b.end();
        if (scars == null) return;
        for (BodyPart p : BodyPart.VALUES) {
            if (p.ordinal() >= scars.length || scars[p.ordinal()] <= 0 || colors != null && p.ordinal() < colors.length && colors[p.ordinal()] == 5) continue;
            float[] c = BodyPainter.center(p);
            int cx = Math.round(x + unit * GRID_W / 2f + (c[0] - 60) * s), cy = Math.round(y + c[1] * s);
            for (int i = 0; i < Math.min(3, scars[p.ordinal()]); i++) g.fill(cx - 1 - i % 2, cy - 2 + i * 2, cx + 2 - i % 2, cy - 1 + i * 2, 0xD0E8DCC8);
        }
    }

    /**
     * Полоса здоровья со снижённым максимумом (П11): цветом — {@code value}, серой штриховкой — то, что отняли
     * следы травм (от {@code max} до 100). Значения 0–100.
     */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, int value, int max, int color) {
        value = Math.max(0, Math.min(100, value));
        max = Math.max(value, Math.min(100, max));
        g.fill(x, y, x + w * value / 100, y + h, color);
        int mx = x + w * max / 100;
        if (mx < x + w) {
            g.fill(mx, y, x + w, y + h, 0xFF3C3C3C);
            for (int px = mx; px < x + w; px++)
                for (int py = y; py < y + h; py++)
                    if ((px + py) % 3 == 0) g.fill(px, py, px + 1, py + 1, 0xFF6E6E6E);
        }
    }

    @Nullable
    public static BodyPart partAt(int x, int y, int unit, double mx, double my) {
        float s = scale(unit);
        return BodyPainter.partAt((mx - x - unit * GRID_W / 2.0) / s + 60, (my - y) / s);
    }
}
