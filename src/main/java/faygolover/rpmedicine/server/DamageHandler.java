package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.item.ProstheticItem;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.InjuryProfile;
import faygolover.rpmedicine.core.Injuries;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.PatientTraits;
import faygolover.rpmedicine.data.DamageRules;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.integration.Integrations;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import org.jetbrains.annotations.Nullable;

import java.util.SplittableRandom;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.stats.StatsService;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Перехват урона (п. 2, 4.6 ТЗ): ванильное здоровье игрока всегда полное, урон превращается в
 * травмы. Обработка на самом низком приоритете — после того, как другие моды (Zero Contact и т.п.)
 * изменили урон, но до ванильной брони, которую мы применяем сами только к закрытой части.
 */
public final class DamageHandler {
    private DamageHandler() {}

    private static final SplittableRandom RANDOM = new SplittableRandom();

    /** Метка типов урона, которые убивают по-настоящему (разрыв Воронки в Zone Artifacts), если так в конфиге. */
    public static final TagKey<DamageType> TRUE_DEATH =
            TagKey.create(Registries.DAMAGE_TYPE,
                    new ResourceLocation(RpMedicine.MODID, "true_death"));

    /** Урон, который должен убивать по-настоящему: /kill, пустота, наши типы смерти, метка true_death (если включено). */
    public static boolean isTrueDeath(DamageSource src) {
        return src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || DownedService.isOwnDeathType(src) || isAnomalyTrueDeath(src);
    }

    static boolean isAnomalyTrueDeath(DamageSource src) {
        return MedicalSettings.get().anomalyTrueDeath && src.is(TRUE_DEATH);
    }

    /**
     * Удушье в стене у того, кого везут, тащат или уложили, — отменить до ванильного урона: иначе модель краснеет
     * и звучит удар, хотя травм нет (G3, Ж5 — каталка и кресло в дверях, 621 запись за 5 минут в журнале).
     */
    public static void onAttack(LivingAttackEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || !event.getSource().is(DamageTypes.IN_WALL)) return;
        if (Medical.isPatient(e) && Medical.placedByOthers(e)) event.setCanceled(true);
    }

    public static void onHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;
        if (!Medical.isPatient(target)) {
            MobInjuries.onHurt(target, event.getSource(), event.getAmount());
            return;
        }
        DamageSource src = event.getSource();
        // Пустота — смерть сразу: здоровье пациента каждый тик доливается до полного, и урон пустоты
        // без этого не убивал (замечание живого теста 8). Так же — разрыв Воронки, если в конфиге включено anomaly_true_death.
        if (src.is(DamageTypes.FELL_OUT_OF_WORLD) || isAnomalyTrueDeath(src)) {
            event.setAmount(Math.max(event.getAmount(), target.getMaxHealth() * 10));
            return;
        }
        if (isTrueDeath(src)) return;
        long t0 = System.nanoTime();
        MedicalState m = Medical.state(target);
        if (m == null) return;
        float amount = event.getAmount();
        event.setCanceled(true);
        if (amount <= 0) return;
        if (target instanceof ServerPlayer tp && src.getEntity() instanceof ServerPlayer by && by != tp) {
            var hit = Medical.data(tp);
            if (hit != null) {
                hit.lastHitBy = by.getUUID();
                hit.lastHitTick = by.server.getTickCount();
            }
        }
        // Отравление и мгновенный урон — без травм (второй этап, п. 13).
        if (VanillaEffects.onMagic(target, m, src, amount)) {
            Profiler.recordOther(System.nanoTime() - t0);
            return;
        }

        // Пули TaCZ: часть тела и исход считает интеграция, раны — в конце тика.
        if (Integrations.handleGunDamage(target, src, amount)) {
            interrupt(target);
            Profiler.recordOther(System.nanoTime() - t0);
            return;
        }

        // Запас поглощения (золотое яблоко) принимает часть урона до травм.
        amount = applyAbsorption(target, src, amount);
        if (amount <= 0) {
            Profiler.recordOther(System.nanoTime() - t0);
            return;
        }
        InjuryProfile prof = DamageRules.INSTANCE.profileFor(src);
        BodyPart part = null;
        double side = 0;
        double reach = -1;
        Set<BodyPart> exposed = null;
        switch (prof.location) {
            case HIT_POINT -> {
                HitResolver.ResolvedHit rh = HitResolver.resolve(target, src, target.getRandom());
                part = rh.part();
                amount = armor(target, part, src, amount);
            }
            case EXPLOSION -> {
                side = HitResolver.sideOf(target, src);
                amount = armorGeneric(target, src, amount);
            }
            case FOCUS -> {
                // Первая часть — по точке удара, если источник её знает (Тесла).
                Vec3 p = HitResolver.hitPoint(target, src);
                if (p != null) part = HitResolver.locate(target, p);
                amount = armorGeneric(target, src, amount);
            }
            case BOTTOM_UP, EXTREMITIES -> {
                Vec3 from = src.getSourcePosition();
                if (prof.spreadFromSource && from != null && prof.location == InjuryProfile.Location.BOTTOM_UP) {
                    // Струя из земли: докуда достаёт — по её верху над ступнями.
                    reach = Math.max(0, Math.min(1, (from.y - target.getY()) / Math.max(0.1, target.getBbHeight())));
                } else {
                    reach = Injuries.spreadReach(prof, Injuries.exposure(m, prof, target.level().getGameTime() / 20.0));
                }
                amount = armorGeneric(target, src, amount);
            }
            // Открытые части: броня их не закрывает.
            case EXPOSED -> {
                exposed = HitResolver.exposedParts(target);
                amount = effectsAndEnchantments(target, src, amount);
            }
            case NONE -> { }
            default -> amount = armorGeneric(target, src, amount);
        }
        boolean masked = prof.inhaled && GasMasks.worn(target);
        applyInjury(target, m, prof, amount, new Injuries.Hit(part, side, reach, exposed, masked), src.getEntity());
        if (src.is(DamageTypeTags.IS_EXPLOSION)) VanillaEffects.onExplosion(target, m, amount);
        Profiler.recordOther(System.nanoTime() - t0);
    }

    /** Применить урон к пациенту: мгновенная смерть или раны. Общий путь для обычного урона и пуль. */
    public static void applyInjury(LivingEntity target, MedicalState m, InjuryProfile prof, double amount, BodyPart part, double side,
                                   @Nullable Entity killer) {
        applyInjury(target, m, prof, amount, Injuries.Hit.of(part, side), killer);
    }

    public static void applyInjury(LivingEntity target, MedicalState m, InjuryProfile prof, double amount, Injuries.Hit hit,
                                   @Nullable Entity killer) {
        if (amount <= 0) return;
        Medical.markHurt(target);
        MedicalSettings s = MedicalSettings.get();
        // Живучесть (запрос 26.11): любой урон — оружие, падение, чужие моды — сходится сюда и весит меньше.
        // Стимуляторы «новые раны легче» — тут же.
        amount = amount / toughness(target, m, s) * woundFactor(m);
        if (amount <= 0) return;
        // Правила тела других модов (RP Boss): что не накладывать — маска для ядра.
        BodyRulesService.refresh(target, m);
        PatientTraits traits = Medical.traits(target);
        BodyPart part = hit.part();
        if (part != null && Injuries.isInstantlyLethal(part, amount, s) && m.down != MedicalState.Down.CLINICAL
                && !faygolover.rpmedicine.core.BodyRules.forbids(m, faygolover.rpmedicine.core.BodyRules.HEADSHOT_DEATH)) {
            Injuries.apply(m, prof, amount, hit, traits, RANDOM.split(), s);
            DownedService.lethal(target, DownedService.FINISHED, killer, true);
        } else {
            Injuries.Report rep = Injuries.apply(m, prof, amount, hit, traits, RANDOM.split(), s);
            // Ранен в воде — грязная рана, выше шанс заражения (второй этап, п. 5.1).
            if (target.isInWater()) for (var w : rep.wounds) w.infectionRisk = Math.max(w.infectionRisk, s.dirtyWaterInfectionFactor);
            if (target instanceof ServerPlayer sp) Feedback.onInjury(sp, rep);
            MedcardHooks.injury(target, rep, part, killer, prof.wound);
            for (Limbs.Cut a : rep.amputated) LimbDrops.drop(target, a);
            for (var off : rep.detached) for (var st : ProstheticItem.takeOff(off)) target.spawnAtLocation(st, 0.3f);
            StatsService.injury(target, prof.id, part, killer, rep.totalSeverity);
        }
        Medical.changed(target);
        interrupt(target);
    }

    /** Итоговая живучесть: конфиг (только игрокам) × свой множитель × правила тела других модов (RP Boss), от 0,05. */
    public static double toughness(LivingEntity target, MedicalState m, MedicalSettings s) {
        double cfg = target instanceof Player ? s.toughness : 1.0;
        return Math.max(0.05, cfg * m.toughness * BodyRulesService.toughness(target));
    }

    /** Стимуляторы: новые раны легче (или тяжелее при откате). */
    static double woundFactor(MedicalState m) {
        return 1 - Math.max(-1, Math.min(0.9, m.effect(faygolover.rpmedicine.core.DrugEffect.WOUND_RESIST)));
    }

    private static void interrupt(LivingEntity target) {
        if (target instanceof ServerPlayer sp) ActionManager.cancel(sp, "rpmedicine.action.interrupted_damage");
    }

    /** Ванильная броня — только если попали в часть, закрытую бронёй (п. 2.3 ТЗ). */
    static float armor(LivingEntity target, BodyPart part, DamageSource src, float amount) {
        EquipmentSlot slot = switch (part.kind) {
            case HEAD -> EquipmentSlot.HEAD;
            case TORSO, ARM -> EquipmentSlot.CHEST;
            case LEG -> EquipmentSlot.LEGS;
            case FOOT -> EquipmentSlot.FEET;
        };
        ItemStack piece = target.getItemBySlot(slot);
        if (!piece.isEmpty() && !src.is(DamageTypeTags.BYPASSES_ARMOR)) {
            float reduced = CombatRules.getDamageAfterAbsorb(amount, (float) target.getArmorValue(),
                    (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
            double k = ServerConfig.PROTECTED_ARMOR_EFFECT.get();
            amount = (float) (amount - (amount - reduced) * k);
            if (piece.isDamageableItem() && !(target instanceof Player p && p.getAbilities().instabuild))
                piece.hurtAndBreak(Math.max(1, (int) (amount / 4)), target, e -> e.broadcastBreakEvent(slot));
        }
        return effectsAndEnchantments(target, src, amount);
    }

    /** Броня по части для урона пули без Zero Contact. */
    public static float armorFor(LivingEntity target, BodyPart part, float amount) {
        return armor(target, part, target.damageSources().generic(), amount);
    }

    /** Списать поглощение (золотое яблоко): общая логика для обычного урона и пуль. */
    public static float applyAbsorption(LivingEntity target, @Nullable DamageSource src, float amount) {
        if (amount <= 0 || target.getAbsorptionAmount() <= 0) return amount;
        if (src != null && src.is(DamageTypeTags.BYPASSES_EFFECTS)) return amount;
        float absorbed = Math.min(target.getAbsorptionAmount(), amount);
        target.setAbsorptionAmount(target.getAbsorptionAmount() - absorbed);
        return amount - absorbed;
    }

    /** Применить эффект Сопротивления урону и зачарования Защиты к пуле по переключателям конфига. */
    public static float applyBulletEffects(LivingEntity target, @Nullable DamageSource src, float amount) {
        if (amount <= 0) return 0;
        if (ServerConfig.BULLETS_ALLOW_RESISTANCE.get() && target.hasEffect(MobEffects.DAMAGE_RESISTANCE)
                && (src == null || !src.is(DamageTypeTags.BYPASSES_RESISTANCE))) {
            int amp = target.getEffect(MobEffects.DAMAGE_RESISTANCE).getAmplifier() + 1;
            amount = Math.max(0, amount * (1 - amp * 0.2f));
        }
        if (ServerConfig.BULLETS_ALLOW_PROTECTION_ENCHANT.get()
                && (src == null || !src.is(DamageTypeTags.BYPASSES_ENCHANTMENTS))) {
            DamageSource effSrc = src != null ? src : target.damageSources().generic();
            int prot = EnchantmentHelper.getDamageProtection(target.getArmorSlots(), effSrc);
            if (prot > 0) amount = CombatRules.getDamageAfterMagicAbsorb(amount, prot);
        }
        return amount;
    }

    /** Ненаправленный урон (взрыв, падение, огонь): ванильная броня как обычно. */
    static float armorGeneric(LivingEntity target, DamageSource src, float amount) {
        if (!src.is(DamageTypeTags.BYPASSES_ARMOR))
            amount = CombatRules.getDamageAfterAbsorb(amount, (float) target.getArmorValue(), (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        return effectsAndEnchantments(target, src, amount);
    }

    private static float effectsAndEnchantments(LivingEntity target, DamageSource src, float amount) {
        if (target.hasEffect(MobEffects.DAMAGE_RESISTANCE) && !src.is(DamageTypeTags.BYPASSES_RESISTANCE)) {
            int amp = target.getEffect(MobEffects.DAMAGE_RESISTANCE).getAmplifier() + 1;
            amount = Math.max(0, amount * (1 - amp * 0.2f));
        }
        if (!src.is(DamageTypeTags.BYPASSES_ENCHANTMENTS)) {
            int prot = EnchantmentHelper.getDamageProtection(target.getArmorSlots(), src);
            if (prot > 0) amount = CombatRules.getDamageAfterMagicAbsorb(amount, prot);
        }
        return amount;
    }

    /** Лечение от зелий и чужих модов не лечит, а ускоряет заживление (п. 4.6 ТЗ). */
    public static void onHeal(LivingHealEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || !Medical.isPatient(e)) return;
        MedicalState m = Medical.state(e);
        event.setCanceled(true);
        if (m != null && event.getAmount() > 0) {
            m.healBoostSeconds += event.getAmount() * ServerConfig.VANILLA_HEAL_BOOST_SECONDS.get();
            Medical.changed(e);
        }
    }

    /**
     * Режим «без смерти»: смерть от чужих причин (не /kill, не пустота, не наши типы) отменяется и
     * заменяется клинической смертью.
     */
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        if (!(e instanceof ServerPlayer) && !(e instanceof BodyStubEntity)) return;
        if (!MedicalSettings.get().noDeathMode || isTrueDeath(event.getSource())) return;
        event.setCanceled(true);
        e.setHealth(e.getMaxHealth());
        DownedService.lethal(e, DownedService.BRAIN_DEATH, null);
    }
}
