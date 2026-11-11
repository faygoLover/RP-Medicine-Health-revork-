package faygolover.rpmedicine.integration;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.RpIds;
import faygolover.rpmedicine.core.PatientTraits;
import faygolover.rpmedicine.core.Skill;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

import java.util.OptionalInt;

/**
 * Навыки и черты через RP Core (обязательная зависимость). Кто их ведёт — Core знает сам: с RP Perks
 * уровень «Медицины» и черты берутся из перков, без него навыка нет — все работают как на максимальном
 * уровне (решение автора, итоговый дизайн §3.1), черт нет.
 */
public final class CoreCompat {
    /** Твёрдость руки в мини-играх от стресса и недосыпа, доля. */
    public static double steadiness(net.minecraft.world.entity.player.Player p, faygolover.rpmedicine.core.MedicalSettings s) {
        double t = (faygolover.rpcore.api.RpCoreAPI.stress(p) - s.stressSteadyFrom) / Math.max(1, 100 - s.stressSteadyFrom);
        double k = 1 - s.stressSteadyLoss * Math.max(0, Math.min(1, t));
        int stage = faygolover.rpcore.api.RpCoreAPI.sleepStage(p);
        if (stage == 2) k *= 1 - s.sleepSteadyStage2;
        else if (stage >= 3) k *= 1 - s.sleepSteadyStage3;
        return k;
    }

    private CoreCompat() {}

    /** Ведёт ли кто-то навык «Медицина» (установлен RP Perks). */
    public static boolean medicineManaged() {
        return RpCoreAPI.isSkillManaged(RpIds.MEDICINE);
    }

    /** Уровень «Медицины» от Core; без RP Perks — максимальный. */
    public static int medicineLevel(Player player) {
        OptionalInt lvl = RpCoreAPI.skill(player, RpIds.MEDICINE);
        return lvl.isPresent() ? Skill.clamp(lvl.getAsInt()) : Skill.MAX_LEVEL;
    }

    /** Записать уровень в RP Perks (через Core); {@code level < 0} — сбросить. false — навык никто не ведёт. */
    public static boolean setMedicine(Player player, int level) {
        return RpCoreAPI.setSkill(player, RpIds.MEDICINE, level);
    }

    /** Сила 0–10 (RP Perks); без него — средняя (4). */
    public static int strength(Player player) {
        OptionalInt lvl = RpCoreAPI.skill(player, RpIds.STRENGTH);
        return lvl.isPresent() ? lvl.getAsInt() : 4;
    }

    /** Сила как множитель: 4 — 1.0, каждый уровень ±7,5 % (0 — 0.7, 10 — 1.45). */
    public static double strengthFactor(Player player) {
        return 1.0 + (strength(player) - 4) * 0.075;
    }

    public static PatientTraits traits(Player player) {
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        PatientTraits t = new PatientTraits(has(player, RpIds.TOUGH), has(player, RpIds.FRAGILE), has(player, RpIds.BRAVE),
                has(player, RpIds.COWARD), left, has(player, RpIds.DIABETIC), has(player, RpIds.SMOKER),
                has(player, RpIds.ALCOHOLIC), has(player, RpIds.TEETOTALER), has(player, RpIds.CAFFEINE_ADDICT));
        t.hardy = has(player, RpIds.HARDY);
        t.delicate = has(player, RpIds.DELICATE);
        t.alcoholAddict = has(player, RpIds.ALCOHOL_ADDICT);
        t.asthmatic = has(player, RpIds.ASTHMATIC);
        t.hemophobic = has(player, RpIds.HEMOPHOBIC);
        t.amputee = has(player, RpIds.AMPUTEE);
        t.sunSensitive = has(player, RpIds.SUN_SENSITIVE);
        t.lucky = has(player, LUCKY);
        t.scarred = has(player, SCARRED);
        return t;
    }

    /** Удачливый: черта без константы в Core 0.12 (RP Perks 2.8.1). */
    private static final net.minecraft.resources.ResourceLocation LUCKY = new net.minecraft.resources.ResourceLocation("rpcore", "lucky");
    /** «Лицо со шрамом» (RP Perks 2.11.0, П11): своя константа — Core для неё пересобирать не нужно. */
    public static final net.minecraft.resources.ResourceLocation SCARRED = new net.minecraft.resources.ResourceLocation("rpcore", "scarred");

    /** Время медицинских действий: Расторопный быстрее, Медлительный медленнее. */
    public static double workFactor(Player player, faygolover.rpmedicine.core.MedicalSettings s) {
        if (has(player, RpIds.QUICK_WORKER)) return s.quickWorkerFactor;
        if (has(player, RpIds.SLOW_WORKER)) return s.slowWorkerFactor;
        return 1.0;
    }

    /** Мини-игры: Ловкий легче, Плохая координация труднее (как в RP Sports). */
    public static double minigameEase(Player player, faygolover.rpmedicine.core.MedicalSettings s) {
        double k = 1.0;
        if (has(player, RpIds.AGILE)) k *= s.agileMinigameEase;
        if (has(player, RpIds.CLUMSY)) k *= s.clumsyMinigameEase;
        return k;
    }

    /** Множитель заживления от черт: быстрое и медленное заживление. */
    public static double healingFactor(Player player, faygolover.rpmedicine.core.MedicalSettings s) {
        double f = 1.0;
        if (has(player, RpIds.FAST_HEALING)) f *= s.fastHealingFactor;
        if (has(player, RpIds.SLOW_HEALING)) f *= s.slowHealingFactor;
        return f;
    }

    /** Множитель иммунитета от черт. */
    public static double immunityFactor(Player player, faygolover.rpmedicine.core.MedicalSettings s) {
        double f = 1.0;
        if (has(player, RpIds.STRONG_IMMUNITY)) f *= s.strongImmunityFactor;
        if (has(player, RpIds.WEAK_IMMUNITY)) f *= s.weakImmunityFactor;
        return f;
    }

    private static boolean has(Player p, net.minecraft.resources.ResourceLocation trait) {
        return RpCoreAPI.hasTrait(p, trait);
    }
}
