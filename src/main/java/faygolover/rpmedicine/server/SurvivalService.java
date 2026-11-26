package faygolover.rpmedicine.server;

import faygolover.rpcore.api.NutritionProvider;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.core.DrugEffect;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.StepInput;
import faygolover.rpmedicine.integration.CoreNutrition;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.lso.LsoCompat;
import net.minecraft.server.level.ServerPlayer;
import faygolover.rpcore.api.BodyNorms;
import faygolover.rpcore.api.BodyProfile;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.RpIds;
import faygolover.rpmedicine.integration.CoreCompat;

/**
 * Голод, жажда, температура среды. Голод и жажду с 0.3.0 ведёт RP Culinary (через RP Core,
 * {@link CoreNutrition}): сытость в калориях, вода, нутриенты, вес. Без него — ванильная сытость и вода LSO
 * (если стоит). Температура среды: с LSO — его, лихорадка поднимает его температуру; без LSO — простые правила.
 */
public final class SurvivalService {
    private SurvivalService() {}

    /** Шаг физиологии: вода, сытость, среда во входные данные. */
    public static void prepareStep(ServerPlayer sp, MedicalData d, StepInput in, double sprintSeconds) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = d.state;
        NutritionProvider n = CoreNutrition.provider();
        if (CoreNutrition.pull(sp, d) && n != null) {
            in.satiety = Math.min(1, n.satiety(sp));
            in.energyBalance = RpCoreAPI.energyBalance(sp);
            in.hydration = n.handles(RpIds.FOOD_THIRST) ? m.thirst / 100.0 : 1.0;
        } else {
            in.satiety = sp.getFoodData().getFoodLevel() / 20.0;
            double h = Integrations.lso() ? LsoCompat.hydration(sp) : -1;
            in.hydration = h < 0 ? 1 : h;
            m.thirst = in.hydration * 100;
        }
        double stressShare = (RpCoreAPI.stress(sp) - s.stressPulseFrom) / Math.max(1, s.stressPulseFull - s.stressPulseFrom);
        m.stressHeartRate = s.stressPulseMax * Math.max(0, Math.min(1, stressShare));
        // Покой и сон (решение 10.11): кровать или спальник — бонус и без сна (медкровать даёт свой, больше), сон — сверху.
        in.healFactor *= restFactor(sp, d, s, RpCoreAPI.asleep(sp));
        if (RpCoreAPI.asleep(sp)) in.immunityFactor *= s.immunitySleepFactor;
        // Перки RP Perks через черты Core: «Живучий»/«Хрупкий» — заживление, «Турист»/«Домашний» — иммунитет.
        in.healFactor *= CoreCompat.healingFactor(sp, s);
        // Анкета тела RP Core: возраст — заживление, пол, рост и вес — объём крови по Надлеру.
        BodyProfile prof = RpCoreAPI.profile(sp);
        MedicalState pm = m;
        if (prof.filled()) {
            in.healFactor *= BodyNorms.ageHealing(prof.age());
            pm.profileBloodMl = BodyNorms.bloodVolumeMl(prof.sex(), prof.heightCm(), pm.weightKg);
        } else {
            pm.profileBloodMl = 0;
        }
        in.immunityFactor *= CoreCompat.immunityFactor(sp, s);
        boolean survival = !sp.isCreative() && !sp.isSpectator();
        if (Integrations.lso()) {
            in.ambientTempShift = LsoCompat.temperatureOffset(sp) * s.lsoTempScale;
            // Лихорадка поднимает температуру LSO; модификатор обновляется, только когда заметно изменился.
            double fever = Math.max(0, m.bodyTemp - s.normalBodyTemp - 0.3) * s.feverToLso;
            if (Double.isNaN(d.lastLsoFever) || Math.abs(fever - d.lastLsoFever) > 0.25 || (fever == 0 && d.lastLsoFever != 0)) {
                LsoCompat.setFever(sp, fever);
                d.lastLsoFever = fever;
            }
        } else {
            in.ambientTempShift = survival ? ambient(sp, s) : 0;
        }
        // Стимуляторы (запрос 26.11): СТ-9 — жара не страшна, СТ-12 — холод.
        if (in.ambientTempShift > 0) in.ambientTempShift *= 1 - Math.max(0, Math.min(1, m.effect(DrugEffect.COOLING)));
        else if (in.ambientTempShift < 0) in.ambientTempShift *= 1 - Math.max(0, Math.min(1, m.effect(DrugEffect.WARMING)));
    }

    /** Кровать и сон для заживления: обычная кровать — {@code bedRestHealFactor} (медкровать считает {@code HospitalService}), сон — сверху. */
    public static double restFactor(ServerPlayer sp, MedicalData d, MedicalSettings s, boolean asleep) {
        double k = d.bedPos == null && sp.isSleeping() ? s.bedRestHealFactor : 1.0;
        return asleep ? k * s.sleepHealFactor : k;
    }

    /** Простые правила среды без LSO: холодный и жаркий биом, рыхлый снег. */
    static double ambient(ServerPlayer sp, MedicalSettings s) {
        if (sp.isInPowderSnow || sp.wasInPowderSnow) return s.powderSnowTempShift;
        float t = sp.level().getBiome(sp.blockPosition()).value().getBaseTemperature();
        if (t <= 0.15f) return s.coldBiomeTempShift;
        if (t >= 1.5f) return s.hotBiomeTempShift;
        return 0;
    }

    /** Прокрутка голода {@code /rptime} без RP Culinary (и при входе вышедшего): голод и жажда за {@code hours} часов. */
    public static void advance(ServerPlayer sp, double hours) {
        NutritionProvider n = CoreNutrition.provider();
        if (n != null) {
            n.advance(sp, hours);
            MedicalData d = Medical.data(sp);
            if (d != null) CoreNutrition.pull(sp, d);
            Medical.changed(sp);
            return;
        }
        MedicalSettings s = MedicalSettings.get();
        var food = sp.getFoodData();
        food.setFoodLevel(Math.max(0, food.getFoodLevel() - (int) Math.round(s.foodLossPerHour * hours)));
        food.setSaturation(0);
        if (Integrations.lso()) LsoCompat.loseThirst(sp, s.lsoThirstLossPerHour * hours);
        Medical.changed(sp);
    }

    /** Офлайн (тело): запомнить, сколько часов прокрутить при входе. */
    public static void advanceOffline(MedicalState m, double hours) {
        m.pendingFoodHours += hours;
    }

    /** Вход: прокрутить голод, накопленный {@code /rptime … offline}, пока игрока не было. */
    public static void onLogin(ServerPlayer sp) {
        MedicalState m = Medical.state(sp);
        if (m == null || m.pendingFoodHours <= 0) return;
        double hours = m.pendingFoodHours;
        m.pendingFoodHours = 0;
        advance(sp, hours);
    }
}
