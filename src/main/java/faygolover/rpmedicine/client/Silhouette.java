package faygolover.rpmedicine.client;

import faygolover.rpmedicine.core.BodyPart;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

/** Силуэт из девяти частей (вид спереди: правая сторона тела — слева на экране). Размеры в условных единицах 16×32. */
public final class Silhouette {
    private Silhouette() {}

    /** {x, y, w, h} в единицах сетки 16×32. */
    private static final int[][] RECTS = new int[9][];

    static {
        RECTS[BodyPart.HEAD.ordinal()] = new int[]{6, 0, 4, 4};
        RECTS[BodyPart.CHEST.ordinal()] = new int[]{5, 5, 6, 6};
        RECTS[BodyPart.ABDOMEN.ordinal()] = new int[]{5, 11, 6, 4};
        RECTS[BodyPart.RIGHT_ARM.ordinal()] = new int[]{2, 5, 3, 10};
        RECTS[BodyPart.LEFT_ARM.ordinal()] = new int[]{11, 5, 3, 10};
        RECTS[BodyPart.RIGHT_LEG.ordinal()] = new int[]{5, 15, 3, 13};
        RECTS[BodyPart.LEFT_LEG.ordinal()] = new int[]{8, 15, 3, 13};
        RECTS[BodyPart.RIGHT_FOOT.ordinal()] = new int[]{4, 28, 4, 2};
        RECTS[BodyPart.LEFT_FOOT.ordinal()] = new int[]{8, 28, 4, 2};
    }

    public static final int GRID_W = 16;
    public static final int GRID_H = 30;

    /** Цвет состояния 0–4. */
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

    /** Рисует силуэт; {@code unit} — пикселей на единицу сетки. */
    public static void draw(GuiGraphics g, int x, int y, int unit, byte[] colors, @Nullable BodyPart selected, @Nullable BodyPart hover) {
        draw(g, x, y, unit, colors, null, selected, hover);
    }

    /** То же со шрамами: {@code scars} по частям 0 — нет, 1 — есть, 2 — от первого порога следов, 3 — от второго (П11). */
    public static void draw(GuiGraphics g, int x, int y, int unit, byte[] colors, @Nullable byte[] scars, @Nullable BodyPart selected, @Nullable BodyPart hover) {
        for (BodyPart p : BodyPart.VALUES) {
            int[] r = RECTS[p.ordinal()];
            int x0 = x + r[0] * unit;
            int y0 = y + r[1] * unit;
            int x1 = x0 + r[2] * unit - (unit > 2 ? 1 : 0);
            int y1 = y0 + r[3] * unit - (unit > 2 ? 1 : 0);
            int c = colors != null && p.ordinal() < colors.length ? colors[p.ordinal()] : 0;
            g.fill(x0, y0, x1, y1, color(c, true));
            if (scars != null && p.ordinal() < scars.length && scars[p.ordinal()] > 0 && c != 5) drawScars(g, x0, y0, x1, y1, scars[p.ordinal()]);
            if (p == selected) g.renderOutline(x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, 0xFFFFFFFF);
            else if (p == hover) g.renderOutline(x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, 0xFFAAAAAA);
        }
    }

    /** Светлые рубцы поперёк части: чем больше следов, тем больше рубцов. */
    private static void drawScars(GuiGraphics g, int x0, int y0, int x1, int y1, int level) {
        int n = Math.min(3, level);
        int w = x1 - x0, h = y1 - y0;
        if (w < 3 || h < 3) return;
        int len = Math.max(2, w * 2 / 3);
        for (int i = 0; i < n; i++) {
            int ly = y0 + h * (i + 1) / (n + 1);
            int lx = x0 + (w - len) / 2 + (i % 2 == 0 ? 0 : Math.max(1, w / 8));
            g.fill(lx, ly, Math.min(x1, lx + len), ly + 1, 0xD0E8DCC8);
            // Стежки — короткие поперечные черты.
            if (h >= 6) for (int sx = lx + 1; sx < Math.min(x1, lx + len) - 1; sx += 3) g.fill(sx, ly - 1, sx + 1, ly + 2, 0x90E8DCC8);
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
        for (BodyPart p : BodyPart.VALUES) {
            int[] r = RECTS[p.ordinal()];
            int x0 = x + r[0] * unit;
            int y0 = y + r[1] * unit;
            if (mx >= x0 && mx < x0 + r[2] * unit && my >= y0 && my < y0 + r[3] * unit) return p;
        }
        return null;
    }
}
