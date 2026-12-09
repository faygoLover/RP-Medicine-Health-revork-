package faygolover.rpmedicine.integration;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.config.ServerConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import faygolover.rpmedicine.integration.tacz.GunHits;
import faygolover.rpmedicine.integration.zc.ZcCompat;
import net.minecraft.world.entity.player.Player;

/**
 * Мягкие интеграции (п. 9 ТЗ): код для каждого мода в отдельных классах, которые загружаются
 * только при наличии мода. Здесь — только проверки и вызовы через флаги.
 */
public final class Integrations {
    private Integrations() {}

    private static boolean tacz;
    private static boolean zeroContact;
    private static boolean stamina;
    private static boolean curios;
    private static boolean carryOn;
    private static boolean corpse;
    private static boolean voicechat;
    private static boolean lso;
    private static boolean cuffed;

    public static void init() {
        ModList ml = ModList.get();
        tacz = ml.isLoaded("tacz");
        zeroContact = ml.isLoaded("zerocontact");
        stamina = ml.isLoaded("rpstamina");
        curios = ml.isLoaded("curios");
        carryOn = ml.isLoaded("carryon");
        corpse = ml.isLoaded("corpse");
        voicechat = ml.isLoaded("voicechat");
        lso = ml.isLoaded("legendarysurvivaloverhaul");
        cuffed = ml.isLoaded("cuffed");
        if (tacz) MinecraftForge.EVENT_BUS.register(GunHits.class);
        if (tacz && zeroContact) MinecraftForge.EVENT_BUS.register(ZcCompat.class);
        RpMedicine.LOGGER.info("RP Medicine: интеграции — TaCZ {}, Zero Contact {}, RP Stamina {}, Curios {}, Carry On {}, Simple Voice Chat {}, LSO {}, Cuffed {}",
                tacz, zeroContact, stamina, curios, carryOn, voicechat, lso, cuffed);
    }

    /** Предупредить о модах, с которыми RP Medicine конфликтует (п. 9 ТЗ). */
    public static void warnConflicts() {
        if (!ServerConfig.WARN_CONFLICTS.get()) return;
        ModList ml = ModList.get();
        for (String id : new String[]{"tacmed", "playerrevive"}) {
            if (ml.isLoaded(id)) RpMedicine.LOGGER.warn("RP Medicine: установлен мод {} — он конфликтует с RP Medicine (нокдаун, лечение). Его нужно удалить.", id);
        }
        if (ml.isLoaded("legendarysurvivaloverhaul"))
            RpMedicine.LOGGER.warn("RP Medicine: установлен LSO — выключите в его конфиге локальный урон по частям тела, health overhaul и множитель хедшота.");
        if (zeroContact)
            RpMedicine.LOGGER.info("RP Medicine: Zero Contact — его выносливость нужно выключить (своя у RP Stamina).");
    }

    public static boolean tacz() {
        return tacz;
    }

    public static boolean zeroContact() {
        return zeroContact;
    }

    public static boolean stamina() {
        return stamina;
    }

    public static boolean curios() {
        return curios;
    }

    public static boolean carryOn() {
        return carryOn;
    }

    /** Мод Corpse: трупы оставляет он, свои не появляются. */
    public static boolean corpse() {
        return corpse;
    }

    /** Legendary Survival Overhaul: жажда и температура берутся из него. */
    public static boolean lso() {
        return lso;
    }

    public static boolean voicechat() {
        return voicechat;
    }

    /** Связан ли игрок модом Cuffed (наручники, верёвки). */
    public static boolean cuffed(LivingEntity e) {
        return cuffed && e instanceof Player p && CuffedCompat.restrained(p);
    }

    /** Урон от пули TaCZ по пациенту — обрабатывает интеграция. */
    public static boolean handleGunDamage(LivingEntity target, DamageSource src, float amount) {
        return tacz && GunHits.onDamage(target, src, amount);
    }

    /** Хват оружия TaCZ для серверного скелета: 0 — нет, 1 — ствол в руках, 2 — прицеливается. */
    public static int weaponStance(LivingEntity entity) {
        return tacz ? GunHits.weaponStance(entity) : 0;
    }

    public static void endServerTick() {
        if (tacz) GunHits.flush();
    }

    public static void serverStopped() {
        if (tacz) GunHits.clear();
    }

    /** Расход выносливости (переноска тела) — через розетку RP Core. */
    public static void consumeStamina(ServerPlayer sp, float amount) {
        StaminaCompat.consume(sp, amount);
    }

    /** Прибавить выносливость (стимулятор) — через розетку RP Core. */
    public static void addStamina(ServerPlayer sp, float amount) {
        StaminaCompat.add(sp, amount);
    }
}
