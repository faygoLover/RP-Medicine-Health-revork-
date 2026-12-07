package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.Examination.Line;
import faygolover.rpmedicine.core.Examination.View;
import org.junit.jupiter.api.Test;

import java.util.List;

import static faygolover.rpmedicine.core.TestUtil.settings;
import static org.junit.jupiter.api.Assertions.*;

/** Осмотр трупа: причины и строки по восьми трупам макета, время смерти, ничего от живого. */
class AutopsyTest {
    private final MedicalSettings s = settings();

    private List<String> keys(String name, double hours, int lvl) {
        MedicalState m = PanelMockupDump.corpse(name, s);
        String cause = Autopsy.cause(m, Autopsy.Hint.NONE, s);
        Autopsy.die(m);
        return Autopsy.examine(m, lvl, s, 0, false, new Autopsy.Death(cause, 0), hours).general().stream().map(Line::key).toList();
    }

    private void has(String name, double hours, int lvl, String... want) {
        List<String> k = keys(name, hours, lvl);
        for (String w : want) assertTrue(k.contains(w), name + ": нет " + w + " в " + k);
    }

    @Test
    void mockupCorpses() {
        has("Истёк кровью", 0.5, 10, "dead", "dead_pale", "dead_warm", "dead_time_0", "forensic_cause_blood");
        has("Выстрел в голову", 0.5, 10, "dead_warm", "dead_defended", "forensic_cause_head");
        has("Расстрелян", 6, 10, "dead_cold", "dead_time_hours", "forensic_cause_heart");
        has("Разорвало взрывом", 2, 10, "dead_cooling", "dead_time_hours", "forensic_cause_blast");
        has("Сгорел", 5, 10, "dead_charred", "dead_time_unknown", "forensic_cause_burns_smoke", "dead_soot");
        has("Загрызли", 12, 10, "dead_stiff", "forensic_cause_blood");
        has("Вырезали органы", 20, 10, "dead_stiff", "dead_skilled", "forensic_cause_removed_heart");
        has("Замёрз", 20, 10, "dead_frost", "dead_frozen", "dead_time_unknown", "forensic_cause_cold");
    }

    @Test
    void noviceSeesLittle() {
        List<String> k = keys("Выстрел в голову", 0.5, 0);
        assertTrue(k.contains("dead"));
        assertTrue(k.stream().noneMatch(x -> x.startsWith("forensic") || x.startsWith("dead_")), k.toString());
        assertTrue(keys("Выстрел в голову", 0.5, 5).stream().noneMatch(x -> x.startsWith("forensic")));
    }

    @Test
    void onlyBurnedFaceIsUnknown() {
        assertTrue(Autopsy.faceless(PanelMockupDump.corpse("Сгорел", s)));
        assertFalse(Autopsy.faceless(PanelMockupDump.corpse("Выстрел в голову", s)));
    }

    @Test
    void nothingFromTheLiving() {
        for (String name : List.of("Истёк кровью", "Расстрелян", "Разорвало взрывом", "Загрызли", "Вырезали органы", "Замёрз")) {
            MedicalState m = PanelMockupDump.corpse(name, s);
            Autopsy.die(m);
            for (int lvl = 0; lvl <= 10; lvl++) {
                View v = Autopsy.examine(m, lvl, s, 0, false, new Autopsy.Death("blood", 0), 1);
                for (var p : v.parts()) {
                    for (Line l : p.lines())
                        assertFalse(l.key().startsWith("bleeding") || l.key().startsWith("next_step"), name + " " + l.key());
                    for (var k : p.marks()) assertEquals(0, k.bleed(), name);
                }
                for (Line l : v.general())
                    assertFalse(l.key().startsWith("pulse") || l.key().startsWith("breath") || l.key().startsWith("pressure"), name + " " + l.key());
                assertTrue(v.slow().isEmpty() && v.aim().isEmpty(), name);
            }
        }
    }

    @Test
    void hintsAndHealthyBody() {
        MedicalState m = new MedicalState(s);
        assertEquals("unknown", Autopsy.cause(m, Autopsy.Hint.NONE, s));
        assertEquals("asphyxia", Autopsy.cause(m, Autopsy.Hint.ASPHYXIA, s));
        assertEquals("hunger", Autopsy.cause(m, Autopsy.Hint.HUNGER, s));
        assertEquals("cold", Autopsy.cause(m, Autopsy.Hint.COLD, s));
        // Без селезёнки живут: это не причина.
        m.organsMissing |= Organ.SPLEEN.bit();
        assertEquals("unknown", Autopsy.cause(m, Autopsy.Hint.NONE, s));
    }

    @Test
    void timeWords() {
        assertEquals("dead_time_0", Autopsy.time(0.9).key());
        assertEquals("dead_time_1", Autopsy.time(1.2).key());
        assertEquals(6, Autopsy.time(6.3).args()[0]);
        assertEquals(20, Autopsy.time(21).args()[0]);
        assertEquals("dead_time_days", Autopsy.time(49).key());
        assertEquals(2, Autopsy.time(49).args()[0]);
        assertEquals("dead_time_days", Autopsy.time(47).key());
        assertEquals("dead_time_long", Autopsy.time(24 * 30).key());
    }
}
