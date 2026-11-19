package faygolover.rpmedicine.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Общий вход болезней (docs/18_diseases.md, этап 1): реестр, запись, отсчёт до начала, снятие, копирование. */
class DiseasesTest {
    @Test
    void registryHasUniqueIdsAndKnownGroups() {
        Set<String> ids = new HashSet<>();
        for (Diseases.Disease d : Diseases.all()) {
            assertTrue(ids.add(d.id()), "повтор id " + d.id());
            assertNotNull(d.group());
            assertTrue(d.stage() >= 0 && d.stage() <= 7);
        }
        assertNotNull(Diseases.find("scurvy"));
        assertNull(Diseases.find("nope"));
    }

    @Test
    void unknownAndUnimplementedAreRefused() {
        MedicalState m = new MedicalState(TestUtil.settings());
        assertEquals(Diseases.Result.UNKNOWN, Diseases.start(m, "nope", 0, 50));
        assertEquals(Diseases.Result.NOT_IMPLEMENTED, Diseases.start(m, "cold", 0, 50));
        assertTrue(m.diseases.isEmpty());
    }

    @Test
    void delayCountsDownThenRuns() {
        MedicalState m = new MedicalState(TestUtil.settings());
        m.diseases.put("cold", new Diseases.Case("cold", 10, 40));
        Diseases.tick(m, 4);
        assertFalse(m.diseases.get("cold").started());
        Diseases.tick(m, 6);
        assertTrue(m.diseases.get("cold").started());
        Diseases.tick(m, 5);
        assertEquals(5, m.diseases.get("cold").elapsedSeconds, 1e-9);
    }

    @Test
    void zeroSeverityRemovesEntry() {
        MedicalState m = new MedicalState(TestUtil.settings());
        m.diseases.put("cold", new Diseases.Case("cold", 0, 0));
        Diseases.tick(m, 1);
        assertTrue(m.diseases.isEmpty());
    }

    @Test
    void clearResetAndCopy() {
        MedicalState m = new MedicalState(TestUtil.settings());
        m.diseases.put("flu", new Diseases.Case("flu", 3, 60));
        MedicalState c = m.copy();
        assertEquals(60, c.diseases.get("flu").level, 1e-9);
        c.diseases.get("flu").level = 1;
        assertEquals(60, m.diseases.get("flu").level, 1e-9, "копия глубокая");
        assertFalse(m.isQuiet(TestUtil.settings()), "болезнь не даёт уснуть шагу");
        assertTrue(Diseases.clear(m, "flu"));
        assertFalse(Diseases.clear(m, "flu"));
        m.diseases.put("flu", new Diseases.Case("flu", 0, 60));
        m.reset(TestUtil.settings());
        assertTrue(m.diseases.isEmpty(), "смерть и лечение ГМа чистят болезни");
    }

    @Test
    void physiologyStepTicksDiseases() {
        MedicalSettings s = TestUtil.settings();
        MedicalState m = new MedicalState(s);
        m.diseases.put("cold", new Diseases.Case("cold", 2, 40));
        TestUtil.run(m, TestUtil.input(1), s, 3);
        assertTrue(m.diseases.get("cold").started());
    }
}
