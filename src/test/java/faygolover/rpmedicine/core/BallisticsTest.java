package faygolover.rpmedicine.core;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class BallisticsTest {

    @Test
    void shotForceSmoothSaturationAndPellets() {
        assertEquals(1.818, Ballistics.shotForce(2.0, 1, 1.0, 20.0), 0.01);
        assertEquals(4.615, Ballistics.shotForce(6.0, 1, 1.0, 20.0), 0.01);
        assertEquals(6.667, Ballistics.shotForce(10.0, 1, 1.0, 20.0), 0.01);
        assertEquals(14.286, Ballistics.shotForce(50.0, 1, 1.0, 20.0), 0.01);
        // Дробь: 8 дробин от полного залпа T=34
        double pellet = Ballistics.shotForce(34.0, 8, 1.0, 20.0);
        assertEquals(Ballistics.shotForce(34.0, 1, 1.0, 20.0) / 8.0, pellet, 1e-9);
    }

    @Test
    void smoothWearAndZeroAtDepleted() {
        assertEquals(0.0, Ballistics.effectiveArmorClass(8, 0.0), 1e-9);
        assertEquals(8.0 * 0.65, Ballistics.effectiveArmorClass(8, 0.5), 1e-9);
        assertEquals(8.0, Ballistics.effectiveArmorClass(8, 1.0), 1e-9);
        // Угол 60° (cos = 0,5) прибавляет ровно +2 класса
        assertEquals(10.0, Ballistics.angledArmorClass(8.0, 0.5), 1e-9);
    }

    @Test
    void airgunNeverPenetratesArmor() {
        SplittableRandom rnd = new SplittableRandom(42);
        for (int i = 0; i < 100; i++) {
            Ballistics.Result r = Ballistics.resolve(
                    new Ballistics.Input(1.5, 0, 2, 1.0, 0.9, 0.4, true, 1.0, false, 5.0), rnd);
            assertNotEquals(Ballistics.Outcome.PENETRATION, r.outcome());
            assertNotEquals(Ballistics.Outcome.UNARMORED, r.outcome());
            assertEquals(0.0, r.woundDamage(), 1e-9);
            assertFalse(r.wearArmor());
        }
    }

    @Test
    void helmetRicochetGivesSingleConcussionAndNoCutDamage() {
        Ballistics.Result r = Ballistics.resolve(
                new Ballistics.Input(6.0, 4, 8, 1.0, 0.85, 0.30, true, 0.35, true, 5.0),
                new SplittableRandom(7));
        assertEquals(Ballistics.Outcome.RICOCHET, r.outcome());
        assertEquals(0.0, r.woundDamage(), 1e-9);
        assertEquals(30.0, r.concussion(), 1e-9);
    }

    @Test
    void armorIsNeverWorseThanUnarmoredAcrossCombinations() {
        Chance gunInt = new Chance(5, 0.02, 0.7);
        Chance gunRib = new Chance(15, 0.015, 0.6);
        Chance plateInt = new Chance(15, 0.01, 0.2);
        Chance plateRib = new Chance(10, 0.02, 0.5);

        for (double rawT : new double[]{5.0, 8.0, 12.0, 25.0, 50.0}) {
            double d = Ballistics.shotForce(rawT, 1, 1.0, 20.0);
            double bareSev = d / 1.5 * 5.0;
            double bareInt = gunInt.at(bareSev);
            double bareRib = gunRib.at(bareSev);

            for (int pClass : new int[]{4, 6, 10, 14, 18}) {
                double prevExpectedSev = Double.POSITIVE_INFINITY;
                for (int aClass = 1; aClass <= 12; aClass++) {
                    double p = Ballistics.penetrationChance(pClass, aClass);
                    double penSev = (d * 0.85) / 1.5 * 5.0;
                    double stopSev = (d * 0.40) / 1.5 * 5.0;

                    double expSev = p * penSev + (1.0 - p) * stopSev;
                    double expInt = p * gunInt.at(penSev) + (1.0 - p) * plateInt.at(stopSev);
                    double expRib = p * gunRib.at(penSev) + (1.0 - p) * plateRib.at(stopSev);

                    assertTrue(expSev <= bareSev + 1e-9, "Expected severity worse than bare");
                    assertTrue(expInt <= bareInt + 1e-9, "Expected internal bleed worse than bare");
                    assertTrue(expRib <= bareRib + 1e-9, "Expected rib fracture worse than bare");
                    assertTrue(expSev <= prevExpectedSev + 1e-9, "Higher armor class gave more expected severity");
                    prevExpectedSev = expSev;
                }
            }
        }
    }

    /** Незнакомая дробь: класс от одной дробины, а не от всего выстрела. Испорченные числа не дают NaN в ране. */
    @Test
    void unknownPelletsAndBrokenNumbers() {
        assertEquals(2, Ballistics.fallbackPenetrationClass(Ballistics.shotForce(34.0, 8, 1.0, 20.0)));
        assertEquals(0.0, Ballistics.shotForce(Double.NaN, 1, 1.0, 20.0));
        assertTrue(Ballistics.shotForce(10.0, 1, Double.NaN, 20.0) > 0);
        var r = Ballistics.resolve(new Ballistics.Input(5, 4, 4, Double.NaN, Double.NaN, Double.NaN, true, Double.NaN, false, 5),
                new java.util.SplittableRandom(1));
        assertTrue(Double.isFinite(r.woundDamage()));
    }
}
