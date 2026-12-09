package faygolover.rpmedicine.integration.tacz;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.entity.EntityKineticBullet;
import faygolover.rpcore.api.hitbox.BoxHit;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.Ballistics;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Injuries;
import faygolover.rpmedicine.core.InjuryProfile;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.data.AmmoRules;
import faygolover.rpmedicine.data.DamageRules;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.zc.ZcCompat;
import faygolover.rpmedicine.server.ArmorProtection;
import faygolover.rpmedicine.server.DamageHandler;
import faygolover.rpmedicine.server.HitResolver;
import faygolover.rpmedicine.server.InteractionHandler;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Пули TaCZ в единой системе баллистики и 11-боксового скелета (docs/20_hit_design.md, docs/20_hit_design_gemini.md).
 * Одно попадание TaCZ вызывает два {@code LivingHurtEvent} за тик, поэтому выстрелы накапливаются в {@link #PENDING}
 * с сохранением порядка и обрабатываются один раз в конце тика ({@link #flush}) через {@link Ballistics} и {@link ArmorProtection}.
 */
public final class GunHits {
    private GunHits() {}

    private record Key(int bullet, int target) {}

    private static final class Pending {
        LivingEntity target;
        Entity shooter;
        float rawBulletDamage = -1f;
        int pellets = 1;
        float headshotMult = 1f;
        BodyPart part;
        @Nullable BoxHit boxHit;
        @Nullable ResourceLocation ammo;
        @Nullable ZcCompat.CaliberData caliber;
        @Nullable DamageSource lastSource;
        boolean hurtReached;
    }

    private static final Map<Key, Pending> PENDING = new LinkedHashMap<>();
    private static final SplittableRandom RANDOM = new SplittableRandom();

    /** Хват оружия TaCZ для серверного скелета: 0 — без ружья, 1 — держит в руках, 2 — прицеливается. */
    public static int weaponStance(LivingEntity entity) {
        if (!IGun.mainHandHoldGun(entity)) return 0;
        IGunOperator op = IGunOperator.fromLivingEntity(entity);
        if (op != null && op.getSynAimingProgress() > 0.4f) return 2;
        return 1;
    }

    /**
     * До Zero Contact (который слушает на NORMAL): забираем истинный урон пули на этой дистанции (после модификаторов ствола),
     * число дробин, патрон и геометрию попадания из 11-боксового скелета.
     * Если стоит Zero Contact — снимаем флаг хедшота в событии, чтобы {@code PlateDamageEvent.damageHelmet} не ломал шлем дважды;
     * после него флаг возвращает {@link #onPreAfterZc}.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPreBeforeZc(EntityHurtByGunEvent.Pre e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getHurtEntity() instanceof LivingEntity target) || !Medical.isPatient(target)) {
            return;
        }
        Entity bulletEnt = e.getBullet();
        if (bulletEnt == null) return;
        Pending p = PENDING.computeIfAbsent(new Key(bulletEnt.getId(), target.getId()), k -> new Pending());
        p.target = target;
        p.shooter = e.getAttacker();
        p.rawBulletDamage = e.getBaseAmount();
        p.headshotMult = e.getHeadshotMultiplier();
        if (bulletEnt instanceof EntityKineticBullet kb) readAmmo(p, kb);

        HitResolver.ResolvedHit rh = HitResolver.resolveBullet(target, bulletEnt, p.shooter, e.isHeadShot());
        p.part = rh.part();
        p.boxHit = rh.boxHit();

        if (Integrations.zeroContact() && e.isHeadShot()) {
            e.setHeadshot(false);
        }
    }

    /** После Zero Contact: флаг хедшота по настоящей части тела — от него отметка попадания у стрелка. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPreAfterZc(EntityHurtByGunEvent.Pre e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || e.getBullet() == null || !(e.getHurtEntity() instanceof LivingEntity target)) return;
        Pending p = PENDING.get(new Key(e.getBullet().getId(), target.getId()));
        if (p != null && p.part != null) e.setHeadshot(p.part == BodyPart.HEAD);
    }

    private static void readAmmo(Pending p, EntityKineticBullet bullet) {
        p.ammo = bullet.getAmmoId();
        p.pellets = resolvePelletCount(bullet.getGunId());
        if (Integrations.zeroContact()) {
            p.caliber = ZcCompat.caliberInfo(bullet, p.pellets);
            p.pellets = p.caliber.pellets();
        }
    }

    private static int resolvePelletCount(@Nullable ResourceLocation gunId) {
        if (gunId == null) return 1;
        return TimelessAPI.getCommonGunIndex(gunId)
                .map(idx -> Math.max(1, idx.getBulletData().getBulletAmount()))
                .orElse(1);
    }

    /** Лежачий, несущий тело и человек с двумя сломанными руками не стреляют. */
    @SubscribeEvent
    public static void onShoot(GunShootEvent e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getShooter() instanceof ServerPlayer sp)) return;
        if (!InteractionHandler.canUseWeapons(sp)) e.setCanceled(true);
    }

    /** Перехват ванильного урона от пули TaCZ: помечаем, что выстрел дошёл до цели (не отменён другим модом). */
    public static boolean onDamage(LivingEntity target, DamageSource src, float amount) {
        if (!(src.getDirectEntity() instanceof EntityKineticBullet bullet)) return false;
        // Взрыв гранаты или разрывного патрона: источник — та же пуля, но это обычный взрыв, а не второе попадание.
        if (src.is(DamageTypeTags.IS_EXPLOSION)) return false;
        Pending p = PENDING.computeIfAbsent(new Key(bullet.getId(), target.getId()), k -> new Pending());
        if (p.target == null) {
            p.target = target;
            p.shooter = src.getEntity();
            readAmmo(p, bullet);
        }
        if (p.rawBulletDamage < 0f) {
            p.rawBulletDamage = amount;
        }
        if (p.part == null) {
            HitResolver.ResolvedHit rh = HitResolver.resolveBullet(target, bullet, p.shooter, false);
            p.part = rh.part();
            p.boxHit = rh.boxHit();
        }
        p.lastSource = src;
        p.hurtReached = true;
        return true;
    }

    public static void clear() {
        PENDING.clear();
        TaczHitBridge.clear();
    }

    /** Конец серверного тика: превратить накопленные попадания в раны через единый движок {@link Ballistics}. */
    public static void flush() {
        if (PENDING.isEmpty()) {
            TaczHitBridge.clear();
            return;
        }
        Map<Key, Pending> copy = new LinkedHashMap<>(PENDING);
        PENDING.clear();
        TaczHitBridge.clear();
        for (Pending p : copy.values()) {
            if (!p.hurtReached || p.target == null || p.target.isRemoved() || p.rawBulletDamage <= 0f) continue;
            apply(p);
        }
    }

    private static void apply(Pending p) {
        LivingEntity target = p.target;
        MedicalState m = Medical.state(target);
        if (m == null) return;
        MedicalSettings settings = MedicalSettings.get();

        BodyPart part = p.part != null ? p.part : BodyPart.CHEST;
        boolean isHead = part == BodyPart.HEAD;

        // 1. Свойства патрона: датапак AmmoRules -> Zero Contact CaliberRegistry -> запасная формула round(D) от одной дробины.
        AmmoRules.Spec ammoSpec = AmmoRules.INSTANCE.find(p.ammo);
        boolean airgun = ammoSpec != null && ammoSpec.airgun();
        double fleshFactor = ammoSpec != null ? ammoSpec.fleshFactor() : 1.0;
        int bulletClass = ammoSpec != null ? ammoSpec.penetrationClass() : -1;

        if (p.caliber != null) {
            if (bulletClass < 0) bulletClass = p.caliber.penetrationClass();
            if (ammoSpec == null) fleshFactor = p.caliber.fleshFactor();
        }

        // В TaCZ baseAmount каждой дробины уже поделён на число дробин, поэтому полный урон выстрела = raw * pellets.
        double totalRaw = p.rawBulletDamage * Math.max(1, p.pellets);
        double force = Ballistics.shotForce(totalRaw, p.pellets, fleshFactor, settings.ballisticMaxForce);
        if (bulletClass < 0) bulletClass = airgun ? 0 : Ballistics.fallbackPenetrationClass(force);
        // Класс 0 — отскок без травмы, он только для пневматики.
        if (!airgun) bulletClass = Math.max(1, bulletClass);

        // 2. Единый слой брони на этой части тела и угол встречи к поверхности коробки.
        ArmorProtection.Layer armor = ArmorProtection.resolve(target, part, p.boxHit, p.shooter);
        double cosIncidence = p.boxHit != null ? p.boxHit.cosIncidence() : 1.0;

        Ballistics.Result res = Ballistics.resolve(new Ballistics.Input(
                force,
                bulletClass,
                armor.armorClass(),
                armor.durabilityRatio(),
                armor.penetrateMult(),
                armor.bluntMult(),
                armor.canRicochet(),
                cosIncidence,
                isHead,
                settings.helmetConcussionPerForce
        ), RANDOM.split());

        if (res.wearArmor()) {
            int loss = Math.max(1, (int) Math.round(force * 0.25));
            armor.wearConsumer().accept(loss);
        }

        // 3. Единые правила поглощения, сопротивления и зачарований (с выключателями конфига).
        float woundAmount = (float) res.woundDamage();
        // Множитель хедшота ствола (по умолчанию выключен) — по голове без шлема; шлем его снимает, даже пробитый.
        if (isHead && res.outcome() == Ballistics.Outcome.UNARMORED && p.headshotMult > 0f
                && ServerConfig.HEADSHOT_MULTIPLIER_ENABLED.get()) {
            woundAmount *= p.headshotMult;
        }
        if (woundAmount > 0f && ServerConfig.BULLETS_ALLOW_ABSORPTION.get()) {
            woundAmount = DamageHandler.applyAbsorption(target, p.lastSource, woundAmount);
        }
        if (woundAmount > 0f) {
            woundAmount = DamageHandler.applyBulletEffects(target, p.lastSource, woundAmount);
        }

        // 4. Профиль раны и начисление травмы.
        if (woundAmount > 0f) {
            ResourceLocation rule = selectRule(res.outcome(), airgun, woundAmount, settings);
            InjuryProfile prof = DamageRules.INSTANCE.byId(rule);
            DamageHandler.applyInjury(target, m, prof, woundAmount, part, 0, p.shooter);
        }

        // 5. Контузия и звон при остановке или рикошете шлемом — ровно один раз!
        if (res.concussion() > 0.0) {
            Injuries.addConcussion(m, res.concussion(), RANDOM.split(), settings);
            target.level().playSound(null, target.getX(), target.getEyeY(), target.getZ(),
                    SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 1.3f);
            Medical.changed(target);
        }
    }

    private static ResourceLocation selectRule(Ballistics.Outcome outcome, boolean airgun, float amount, MedicalSettings s) {
        if (airgun) {
            if (outcome == Ballistics.Outcome.UNARMORED || outcome == Ballistics.Outcome.PENETRATION) {
                double sev = amount * s.severityPerDamage;
                return sev >= ServerConfig.AIRGUN_OPEN_SEVERITY.get() ? DamageRules.GUN_AIRGUN_OPEN : DamageRules.GUN_AIRGUN;
            }
            return DamageRules.GUN_AIRGUN;
        }
        return switch (outcome) {
            case UNARMORED, PENETRATION -> DamageRules.GUN_PENETRATION;
            case PLATE -> DamageRules.GUN_PLATE;
            case HELMET -> DamageRules.GUN_HELMET;
            case RICOCHET -> DamageRules.GUN_RICOCHET;
        };
    }
}
