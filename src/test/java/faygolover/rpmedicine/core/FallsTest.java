package faygolover.rpmedicine.core;

import org.junit.jupiter.api.Test;

import static faygolover.rpmedicine.core.TestUtil.settings;
import static org.junit.jupiter.api.Assertions.*;

/** Бытовые падения: ванильный урон и ловля (docs/16_falls.md). */
class FallsTest {

    @Test
    void vanillaDamageMatchesMinecraft() {
        assertEquals(0, Falls.vanillaDamage(3.0, 0, 1));
        assertEquals(1, Falls.vanillaDamage(3.25, 0, 1), "прыжок с 2 блоков");
        assertEquals(2, Falls.vanillaDamage(4.25, 0, 1), "прыжок с 3 блоков");
        assertEquals(0, Falls.vanillaDamage(4.25, 2, 1), "прыгучесть II");
        assertEquals(1, Falls.vanillaDamage(5.0, 0, 0.5), "половинный множитель");
    }

    @Test
    void catchWeakensWithHeight() {
        MedicalSettings s = settings();
        assertEquals(1.0, Falls.heightFactor(5, s), 1e-9);
        assertEquals(1.0, Falls.heightFactor(10, s), 1e-9);
        assertEquals(0.5, Falls.heightFactor(15, s), 1e-9);
        assertEquals(0.0, Falls.heightFactor(20, s), 1e-9);
        assertEquals(0.0, Falls.heightFactor(40, s), 1e-9);
    }

    @Test
    void loadSharedByContribution() {
        MedicalSettings s = settings();
        assertEquals(1.0, Falls.weight(0, 1, s), 1e-9);
        assertEquals(2.0 / 3.0, Falls.weight(0, 2, s), 1e-9);
        assertEquals(1.0 / 3.0, Falls.weight(1, 2, s), 1e-9);
        assertEquals(0.0, Falls.baseReduction(2, s), 1e-9, "третий не считается");
        assertEquals(200.0, Falls.staminaNeed(10, 1.0, s), 1e-9);
        assertEquals(0.0, Falls.catcherDamage(6, 1.0, s), 1e-9, "до порога ловцу не больно");
        assertEquals(2.0, Falls.catcherDamage(10, 1.0, s), 1e-9);
    }
}
