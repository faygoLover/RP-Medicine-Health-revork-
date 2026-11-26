package faygolover.rpmedicine.server;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.RpIds;
import faygolover.rpmedicine.core.DrugEffect;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.integration.CoreNutrition;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.lso.LsoCompat;
import net.minecraft.server.level.ServerPlayer;

/**
 * Боевые стимуляторы в мире (запрос 26.11): голод и жажда через розетку питания Core (без RP Culinary — ванильный
 * голод и вода LSO), галлюцинации через розетку психики (RP Psyche; без неё — голова кружится). Жажду с RP Culinary
 * ведёт ядро ({@code MedicalState.thirst}), здесь — только без него.
 */
public final class StimService {
    private StimService() {}

    public static void step(ServerPlayer sp, MedicalState m, double dt) {
        if (m.stims.isEmpty()) return;
        MedicalSettings s = MedicalSettings.get();
        var food = CoreNutrition.provider();
        double hunger = m.effect(DrugEffect.HUNGER);
        if (hunger > 0) {
            double kcal = hunger * dt / 60.0;
            if (food != null && food.handles(RpIds.FOOD_HUNGER)) food.burnKcal(sp, kcal);
            else sp.causeFoodExhaustion((float) (kcal * s.stimExhaustionPerKcal));
        }
        double thirst = m.effect(DrugEffect.THIRST);
        if (thirst > 0 && (food == null || !food.handles(RpIds.FOOD_THIRST)) && Integrations.lso()) {
            m.stimThirstAcc += thirst * dt / 60.0 * s.stimLsoThirstPerPercent;
            if (m.stimThirstAcc >= 1) {
                int pts = (int) m.stimThirstAcc;
                LsoCompat.loseThirst(sp, pts);
                m.stimThirstAcc -= pts;
            }
        }
        double hall = m.effect(DrugEffect.HALLUCINATION);
        if (hall > 0 && !RpCoreAPI.sanityHit(sp, hall * dt / 60.0))
            m.dizzySeconds = Math.max(m.dizzySeconds, dt + 1);
    }
}
