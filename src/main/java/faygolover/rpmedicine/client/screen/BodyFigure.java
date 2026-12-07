package faygolover.rpmedicine.client.screen;

import faygolover.rpmedicine.client.BodyPainter;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.core.Examination.Mark;
import faygolover.rpmedicine.core.Examination.PartView;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.core.TreatmentAction;
import faygolover.rpmedicine.core.WoundType;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Большое тело панели осмотра: контуры, кости, органы, раны, повязки, жгуты. Кости и органы нарисованы всегда, но
 * серый значит «не знаю»: цвет приходит от сервера только с тем, что осматривающий вправе знать.
 */
final class BodyFigure {
    private BodyFigure() {}

    enum Tab { ALL, BONES, ORGANS }

    static final int W = 120, H = 210;

    private static final int GREY = 0x8B969B, CLEAR = 0xDFE6E2, WHITE = 0xFFFFFF;
    /** Цвета и масштаб ушиба по тяжести 1–4 (лёгкий, средний, тяжёлый, критический). */
    private static final int[] BRUISE_TINT = {0xC8B8E0, 0x9C5EC9, 0xB82D6E, 0xD91A38};
    private static final float[] BRUISE_SCALE = {0.78f, 1.0f, 1.18f, 1.35f};

    /** Места отметок относительно середины части: рука и нога, кисть и стопа, голова, грудь, живот. */
    private static final float[][] LIMB = {{0, 0}, {0, 12}, {0, -11}}, SMALL = {{0, 0}, {0, 5}, {0, -5}},
            HEAD = {{-7, -7}, {7, -6}, {0, 7}}, CHEST = {{-12, 6}, {10, 7}, {-10, -6}, {12, -5}},
            ABDOMEN = {{8, -16}, {-9, -14}, {0, 0}, {0, 14}};

    private static float[][] slots(BodyPart p) {
        return switch (p) {
            case HEAD -> HEAD;
            case CHEST -> CHEST;
            case ABDOMEN -> ABDOMEN;
            default -> p.pos == 2 ? SMALL : LIMB;
        };
    }

    static void draw(GuiGraphics g, int x, int y, Examination.View v, byte[] scars, Tab tab, @Nullable BodyPart selected,
                     @Nullable BodyPart hover, @Nullable Organ selectedOrgan, @Nullable Organ hoverOrgan, @Nullable TreatmentAction held) {
        BodyPainter b = new BodyPainter(g, x, y, 1);
        BodyPart partSel = selectedOrgan != null ? null : selected;
        for (PartView p : v.parts()) if (p.part() != partSel) shape(b, v, p, tab, false, p.part() == hover && hoverOrgan == null, held);
        for (PartView p : v.parts()) if (p.part() == partSel) shape(b, v, p, tab, true, false, held);
        organs(b, v, tab, selectedOrgan, hoverOrgan);
        for (PartView p : v.parts()) bones(b, p, tab);
        for (PartView p : v.parts()) over(b, p, scars[p.part().ordinal()], tab);
        b.end();
    }

    private static void shape(BodyPainter b, Examination.View v, PartView p, Tab tab, boolean selected, boolean hover, @Nullable TreatmentAction held) {
        boolean fits = held != null && Examination.suits(held, v, p.part());
        boolean gone = p.has(PartView.GONE);
        boolean prosthesis = p.has(PartView.PROSTHESIS);
        boolean brokenProst = p.has(PartView.PROSTHESIS_BROKEN);
        boolean internalTab = tab != Tab.ALL;
        int c = brokenProst ? 0x7A3A3A : prosthesis ? 0xB08A5A
                : internalTab ? (gone ? BodyPainter.tint(5) : 0x6A747A) : BodyPainter.tint(gone ? 5 : p.color());
        float fill = fits ? 0.36f : gone && !prosthesis ? 0
                : internalTab && !prosthesis ? 0.08f
                : p.color() == 0 || p.color() == 5 ? 0.13f : 0.38f;
        if (hover && !fits) fill += 0.12f;
        for (String seg : BodyPainter.segments(p.part())) {
            if (fill >= 0.06f) b.segment("fill_", p.part(), seg, fits ? 0x7FB3DD : c, fill);
            if (!internalTab && p.has(PartView.DEAD)) b.segment("fill_", p.part(), seg, 0x2A1A2C, 0.6f);
            String line = (gone || p.color() == 5 || brokenProst) && (!prosthesis || brokenProst) ? "dash_" : selected ? "sel_" : "line_";
            b.segment(line, p.part(), seg, selected ? WHITE : fits ? 0x9FD0F5 : hover ? 0xD5DCDF : c, 1);
        }
    }

    private static void bones(BodyPainter b, PartView p, Tab tab) {
        if (p.has(PartView.GONE)) return;
        boolean known = p.has(PartView.FRACTURE), scan = p.has(PartView.SCANNED);
        int rgb = known ? BodyPainter.tint(p.has(PartView.OPEN_FRACTURE) ? 3 : 2) : scan ? CLEAR : GREY;
        float a = known ? 1 : scan ? 0.85f : tab == Tab.BONES ? 0.8f : 0.5f;
        if (tab == Tab.ORGANS) a = known ? 0.6f : 0.16f;
        else if (tab == Tab.ALL && p.part().isTorso() && !known) a *= 0.6f;
        for (String seg : BodyPainter.segments(p.part())) b.segment("bone_", p.part(), seg, rgb, a);
        if (known && p.part() != BodyPart.CHEST) {
            float[] c = BodyPainter.center(p.part());
            b.mark("crack", c[0], c[1], p.part().pos == 2 ? 0.7f : 1, WHITE, 1);
        }
    }

    /** Порядок отрисовки: сердце поверх лёгких. */
    private static final Organ[] ORDER = {Organ.LUNGS, Organ.HEART, Organ.KIDNEYS, Organ.LIVER, Organ.SPLEEN, Organ.INTESTINES, Organ.BRAIN};

    private static void organs(BodyPainter b, Examination.View v, Tab tab, @Nullable Organ selectedOrgan, @Nullable Organ hoverOrgan) {
        if (tab == Tab.BONES) return;
        for (Organ o : ORDER) {
            int s = v.organs().get(o.ordinal());
            if (s == 5 && o != selectedOrgan || o == Organ.BRAIN && tab == Tab.ALL) continue;
            boolean sel = tab == Tab.ORGANS && o == selectedOrgan;
            boolean hov = tab == Tab.ORGANS && o == hoverOrgan;
            int rgb = sel ? WHITE : s < 0 ? GREY : s == 0 ? CLEAR : s == 5 ? 0x50565A : BodyPainter.tint(s);
            if (hov && !sel) rgb = lighten(rgb);
            float a = sel ? 1.0f : s > 0 && s < 5 ? 1.0f : s == 0 ? (tab == Tab.ORGANS ? 0.75f : 0.55f) : tab == Tab.ORGANS ? 0.85f : 0.3f;
            if (hov && a < 0.95f) a = 0.95f;
            b.sprite("organ_" + o.id, rgb, a);
        }
    }

    private static int lighten(int rgb) {
        int r = Math.min(255, ((rgb >> 16 & 255) + 255) / 2);
        int g = Math.min(255, ((rgb >> 8 & 255) + 255) / 2);
        int b = Math.min(255, ((rgb & 255) + 255) / 2);
        return r << 16 | g << 8 | b;
    }

    /** То, что поверх тела: на вкладках «Кости» и «Органы» только относящееся к ним, без поверхностного. */
    private static void over(BodyPainter b, PartView p, int scars, Tab tab) {
        BodyPart part = p.part();
        float[] c = BodyPainter.center(part);
        boolean limb = part.isLimb();
        List<String> segs = BodyPainter.segments(part);
        if (tab == Tab.BONES) {
            if (p.has(PartView.SPLINT)) b.segment("splint_", part, segs.get(0), WHITE, 1);
            if (p.has(PartView.BULLET)) b.mark("bullet", c[0] + (limb ? 3 : -5), c[1] + (limb ? 5 : -2), 1, WHITE, 1);
            return;
        }
        if (tab == Tab.ORGANS) {
            if (p.has(PartView.OCCLUSIVE)) b.mark("sticker", 48, 58, 1, WHITE, 1);
            if (p.has(PartView.BULLET) && !limb) b.mark("bullet", c[0] - 5, c[1] - 2, 1, WHITE, 1);
            if (p.has(PartView.SUSPECT)) {
                if (part == BodyPart.CHEST) b.mark("suspect", 72, 46, 1, WHITE, 1);
                else if (part == BodyPart.ABDOMEN) b.mark("suspect", 70, 91, 1, WHITE, 1);
            }
            return;
        }
        if (scars > 0 && !p.has(PartView.GONE)) b.mark("scars", c[0], c[1] + (part == BodyPart.HEAD ? -4 : 4), limb ? 0.6f : 1, WHITE, 0.8f);
        List<Mark> open = new ArrayList<>();
        int bands = 0;
        for (Mark m : p.marks()) {
            if (!m.has(Mark.DRESSED)) {
                open.add(m);
                continue;
            }
            // Повязка одна на часть; на животе второй раны хватает и второму поясу.
            int at = part == BodyPart.ABDOMEN ? Math.min(bands, 1) : 0;
            if (bands <= at) b.segment("band_", part, segs.get(at), WHITE, 1);
            if (m.has(Mark.SOAKED)) {
                float y = part == BodyPart.HEAD ? 8 : part == BodyPart.ABDOMEN ? at == 0 ? 76 : 91.5f : c[1];
                b.mark("soak", c[0], y, limb ? 0.8f : 1, WHITE, 1);
            }
            bands++;
        }
        if (p.has(PartView.TOURNIQUET)) b.segment("tq_", part, part == BodyPart.HEAD ? "neck" : segs.get(0), WHITE, 1);
        if (p.has(PartView.SPLINT)) b.segment("splint_", part, segs.get(0), WHITE, 1);
        if (p.has(PartView.OCCLUSIVE)) b.mark("sticker", 48, 58, 1, WHITE, 1);
        // Сначала самые заметные: на конечности помещаются три отметки.
        open.sort(Comparator.comparingInt(m -> -(m.bleed() * 10 + m.color())));
        float[][] slots = slots(part);
        // Середина занята переломом или повязкой — раны выше и ниже.
        int from = limb && (bands > 0 || p.has(PartView.FRACTURE)) ? 1 : 0;
        for (int i = 0; i < open.size() && from + i < slots.length; i++) {
            float[] s = slots[from + i];
            wound(b, open.get(i), c[0] + s[0], c[1] + s[1], part.pos == 2 && limb ? 0.8f : 1);
        }
        if (p.has(PartView.BULLET)) b.mark("bullet", c[0] + (limb ? 3 : -5), c[1] + (limb ? 5 : -2), 1, WHITE, 1);
        if (p.has(PartView.SUSPECT)) {
            if (part == BodyPart.CHEST) b.mark("suspect", 72, 46, 1, WHITE, 1);
            else if (part == BodyPart.ABDOMEN) b.mark("suspect", 70, 91, 1, WHITE, 1);
            else b.mark("suspect", c[0], c[1] - 6, 0.9f, WHITE, 1);
        }
    }

    static void wound(BodyPainter b, Mark m, float x, float y, float k) {
        int rgb = BodyPainter.tint(m.color());
        String name = "wound";
        if (m.has(Mark.SUTURED)) name = "sutured";
        else if (m.type() >= 0) {
            WoundType t = WoundType.byOrdinal(m.type());
            name = t == WoundType.GUNSHOT && m.has(Mark.THROUGH) ? "through" : t.id;
            if (t == WoundType.FROSTBITE) rgb = 0x9FD0F5;
        }
        if (name.equals("bruise")) {
            int idx = Math.max(0, Math.min(BRUISE_TINT.length - 1, m.color() - 1));
            b.mark(name, x, y, k * BRUISE_SCALE[idx], BRUISE_TINT[idx], idx == 0 ? 0.85f : 1.0f);
        } else {
            b.mark(name, x, y, k, name.equals("sutured") ? WHITE : rgb, 1);
        }
        if (m.has(Mark.INFECTED)) b.mark("ring", x, y, k, 0xB9CF3E, 1);
        // Кровь: среднее кровотечение — капля, сильное — капля мигает.
        if (m.bleed() >= 2) {
            float a = m.bleed() >= 3 ? 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 160.0) : 1;
            b.mark("drop", x, y + 4 * k, k, WHITE, Math.max(0.15f, a));
        }
    }

    /** Значок раны в списке. */
    static void icon(GuiGraphics g, Mark m, float cx, float cy) {
        BodyPainter b = new BodyPainter(g, cx, cy, 1);
        if (m.has(Mark.DRESSED)) b.mark("cloth", 0, 0, 1, WHITE, 1);
        else wound(b, new Mark(m.type(), m.color(), 0, m.flags()), 0, 0, m.has(Mark.THROUGH) && !m.has(Mark.SUTURED) ? 0.75f : 0.9f);
        b.end();
    }
}
