package faygolover.rpmedicine.server;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Совпадение поля аллергий медкарты с препаратом (docs/18, анафилаксия). */
class AllergyTriggerTest {
    @Test
    void matchesDrugOrItemWord() {
        assertTrue(AllergyTrigger.matches("Пенициллин, ceftriaxone", "ceftriaxone", "rpmedicine:ceftriaxone_ampoule"));
        assertTrue(AllergyTrigger.matches("amoxicillin;x", "amoxicillin", "rpmedicine:amox"));
        assertFalse(AllergyTrigger.matches("пыльца", "ibuprofen", "rpmedicine:ibuprofen"));
        assertFalse(AllergyTrigger.matches("", "ibuprofen", "rpmedicine:ibuprofen"));
        assertFalse(AllergyTrigger.matches("ib", "ibuprofen", "x:y"), "короткие слова не считаются");
    }
}
