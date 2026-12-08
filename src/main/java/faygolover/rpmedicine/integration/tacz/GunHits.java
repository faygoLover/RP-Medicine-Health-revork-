package faygolover.rpmedicine.integration.tacz;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunDamageSourcePart;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.entity.EntityKineticBullet;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.InjuryProfile;
import faygolover.rpmedicine.core.Injuries;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.data.DamageRules;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.zc.ZcBallistic;
import faygolover.rpmedicine.integration.zc.ZcCompat;
import faygolover.rpmedicine.server.DamageHandler;
import faygolover.rpmedicine.server.HitResolver;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import faygolover.rpmedicine.server.InteractionHandler;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Пули TaCZ (п. 3.4 ТЗ). Одно попадание TaCZ — два вызова урона (обычная и бронебойная доля), поэтому
 * урон пули копится за тик и превращается в одну рану в конце тика. При Zero Contact (build-79+)
 * часть тела синхронизируется через {@code ResolveHitBodyPartEvent.Pre}, а точный исход (пробитие,
 * плита, рикошет, шлем) приходит из {@code HitProcessEvent.Pre}; для чужой брони из {@code ballistic_armor}
 * урон и исход считает {@link ZcBallistic}.
 */
public final class GunHits {
    private GunHits() {}

    public enum Outcome { PENETRATION, PLATE, RICOCHET, HELMET }

    private record Key(int bullet, int target) {}

    private static final class Pending {
        LivingEntity target;
        Entity shooter;
        float originalBase = -1;
        boolean originalHeadshot;
        boolean headshot;
        BodyPart part;
        float receivedArmorable;
        float receivedPiercing;
        ResourceLocation ammo;
        Outcome zcOutcome;
        ZcBallistic.Hit foreign;
    }

    private static final Map<Key, Pending> PENDING = new HashMap<>();
    private static final SplittableRandom RANDOM = new SplittableRandom();

    /** До всех модов: исходный урон, хедшот TaCZ и расчёт чужой брони из ballistic_armor. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPreFirst(EntityHurtByGunEvent.Pre e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getHurtEntity() instanceof LivingEntity target) || !Medical.isPatient(target)) return;
        Pending p = PENDING.computeIfAbsent(new Key(e.getBullet().getId(), target.getId()), k -> new Pending());
        p.target = target;
        p.shooter = e.getAttacker();
        p.originalBase = e.getBaseAmount();
        if (e.isHeadShot() && falseHeadshot(target) && partFromBullet(target, e.getBullet()) != BodyPart.HEAD) e.setHeadshot(false);
        p.originalHeadshot = e.isHeadShot();
        if (e.getBullet() instanceof EntityKineticBullet b) p.ammo = b.getAmmoId();
        p.part = p.originalHeadshot ? BodyPart.HEAD : partFromBullet(target, e.getBullet());
        if (Integrations.zeroContact()) {
            // Считаем чужую броню из ballistic_armor здесь — до того как Zero Contact заменит DamageSource на zc_damage
            // (без тега tacz:bullets) и до discard() пули (который удаляет её из BulletBinder).
            DamageSource origSrc = e.getDamageSource(GunDamageSourcePart.NON_ARMOR_PIERCING);
            p.foreign = ZcBallistic.calculate(target, p.part, origSrc, p.originalBase);
        }
    }

    /** После всех модов. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPreLast(EntityHurtByGunEvent.Pre e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getHurtEntity() instanceof LivingEntity target) || !Medical.isPatient(target)) return;
        Pending p = PENDING.get(new Key(e.getBullet().getId(), target.getId()));
        if (p == null) return;
        p.headshot = e.isHeadShot();
        p.part = p.headshot ? BodyPart.HEAD : (p.part != null ? p.part : partFromBullet(target, e.getBullet()));
    }

    /** Вызывается из {@link ZcCompat} на {@code ResolveHitBodyPartEvent.Pre}: уточняет часть тела по точке попадания TaCZ. */
    public static BodyPart resolvePartFromZc(LivingEntity target, Entity bullet, @Nullable DamageSource src,
                                             @Nullable Vec3 hitPos, boolean headshot) {
        Pending p = PENDING.get(new Key(bullet.getId(), target.getId()));
        BodyPart part = headshot && !falseHeadshot(target) ? BodyPart.HEAD
                : (hitPos != null ? HitResolver.locate(target, hitPos)
                : (p != null && p.part != null ? p.part : partFromBullet(target, bullet)));
        if (p != null && p.part != part) {
            p.part = part;
            if (src != null && p.originalBase > 0) p.foreign = ZcBallistic.calculate(target, part, src, p.originalBase);
        }
        return part;
    }

    /** Вызывается из {@link ZcCompat} на {@code HitProcessEvent.Pre}: сохраняет точный исход попадания от Zero Contact. */
    public static void recordZcOutcome(int bulletId, int targetId, Outcome outcome) {
        Pending p = PENDING.get(new Key(bulletId, targetId));
        if (p != null) p.zcOutcome = outcome;
    }

    /** Лежачий, несущий тело и человек с двумя сломанными руками не стреляют. */
    @SubscribeEvent
    public static void onShoot(GunShootEvent e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getShooter() instanceof ServerPlayer sp)) return;
        if (!InteractionHandler.canUseWeapons(sp)) e.setCanceled(true);
    }

    /**
     * Хедшоту TaCZ верить нельзя: он меряет высоту попадания (глаза ± 0,25), а у лежачего глаза на 0,4 при хитбоксе 0,6 —
     * головой считалось почти любое попадание, и случайная пуля по лежачему добивала его. Часть тела — по месту вдоль тела.
     * Ползущего в сознании не касается: он лицом к стрелку.
     */
    private static boolean falseHeadshot(LivingEntity target) {
        return target.getPose() == Pose.SLEEPING || Medical.isDown(target) && HitResolver.isHorizontal(target);
    }

    private static BodyPart partFromBullet(LivingEntity target, Entity bullet) {
        Vec3 start = bullet.position();
        Vec3 motion = bullet.getDeltaMovement();
        Vec3 hit = HitResolver.axisPoint(target, target.getBoundingBox().inflate(0.15), start.subtract(motion), start.add(motion.scale(2)));
        return HitResolver.locate(target, hit != null ? hit : target.getBoundingBox().getCenter());
    }

    /** Урон пулей по пациенту: копим до конца тика. Возвращает true, если урон — от пули. */
    public static boolean onDamage(LivingEntity target, DamageSource src, float amount) {
        if (!(src.getDirectEntity() instanceof EntityKineticBullet bullet)) return false;
        Pending p = PENDING.computeIfAbsent(new Key(bullet.getId(), target.getId()), k -> new Pending());
        if (p.target == null) {
            p.target = target;
            p.shooter = src.getEntity();
            p.ammo = bullet.getAmmoId();
        }
        if (p.part == null) p.part = HitResolver.locate(target, src, target.getRandom());
        if (src.is(DamageTypeTags.BYPASSES_ARMOR)) p.receivedPiercing += amount;
        else p.receivedArmorable += amount;
        return true;
    }

    public static void clear() {
        PENDING.clear();
    }

    /** Конец тика сервера: превратить накопленные попадания в раны. */
    public static void flush() {
        if (PENDING.isEmpty()) return;
        Map<Key, Pending> copy = new HashMap<>(PENDING);
        PENDING.clear();
        for (Pending p : copy.values()) {
            if (p.target == null || p.target.isRemoved()) continue;
            float received = p.receivedArmorable + p.receivedPiercing;
            if (received <= 0) {
                // Шлем остановил пулю целиком: всё равно удар — контузия и звон по каске (замечание 23).
                if (p.part == BodyPart.HEAD && (p.zcOutcome == Outcome.HELMET || p.zcOutcome == Outcome.RICOCHET
                        || (p.zcOutcome == null && Integrations.zeroContact() && ZcCompat.hasHelmet(p.target)))) {
                    helmetStop(p);
                }
                continue;
            }
            if (p.foreign != null) {
                ZcBallistic.wear(p.target, p.foreign.slot());
                p.receivedArmorable = p.foreign.amount();
                p.receivedPiercing = 0;
                if (p.foreign.amount() <= 0) {
                    if (p.part == BodyPart.HEAD) helmetStop(p);
                    continue;
                }
            }
            apply(p);
        }
    }

    private static void apply(Pending p) {
        LivingEntity target = p.target;
        MedicalState m = Medical.state(target);
        if (m == null) return;
        BodyPart part = p.part != null ? p.part : BodyPart.CHEST;
        boolean zc = Integrations.zeroContact();
        float amount;
        if (zc) {
            amount = p.receivedArmorable + p.receivedPiercing;
        } else {
            // Без Zero Contact: ванильная броня, только если попали в закрытую часть.
            amount = DamageHandlerAccess.armor(target, part, p.receivedArmorable) + p.receivedPiercing;
        }
        Outcome outcome = Outcome.PENETRATION;
        if (p.foreign != null) {
            if (p.foreign.ricochet()) outcome = Outcome.RICOCHET;
            else if (p.foreign.stopped()) outcome = part == BodyPart.HEAD ? Outcome.HELMET : Outcome.PLATE;
        } else if (p.zcOutcome != null) {
            outcome = switch (p.zcOutcome) {
                case PLATE -> part == BodyPart.HEAD ? Outcome.HELMET : Outcome.PLATE;
                case HELMET -> part == BodyPart.HEAD ? Outcome.HELMET : Outcome.PLATE;
                default -> p.zcOutcome;
            };
        }
        ResourceLocation rule = switch (outcome) {
            case PENETRATION -> DamageRules.GUN_PENETRATION;
            case PLATE -> p.originalBase >= ServerConfig.ZC_POWERFUL_ROUND_DAMAGE.get() ? DamageRules.GUN_PLATE_HEAVY : DamageRules.GUN_PLATE;
            case RICOCHET -> DamageRules.GUN_RICOCHET;
            case HELMET -> DamageRules.GUN_HELMET;
        };
        // Пневматика (S5 Guns): шарик — синяк, потяжелее неглубокая рана; плита и шлем — отскок, максимум синяк.
        boolean airgun = p.ammo != null && ServerConfig.AIRGUN_AMMO.get().contains(p.ammo.toString());
        if (airgun) {
            if (outcome != Outcome.PENETRATION) {
                amount *= 0.3f;
                outcome = Outcome.RICOCHET;
                rule = DamageRules.GUN_AIRGUN;
            } else {
                double sev = amount * MedicalSettings.get().severityPerDamage;
                rule = sev >= ServerConfig.AIRGUN_OPEN_SEVERITY.get() ? DamageRules.GUN_AIRGUN_OPEN : DamageRules.GUN_AIRGUN;
            }
        }
        InjuryProfile prof = DamageRules.INSTANCE.byId(rule);
        // Запреградная травма (замечание 24): удар — от силы пули, слабее, чем в жизни.
        if (outcome == Outcome.PLATE) amount = (float) Math.max(amount, p.originalBase * ServerConfig.ZC_PLATE_BLUNT_FACTOR.get());
        DamageHandler.applyInjury(target, m, prof, amount, part, 0, p.shooter);
        if (outcome == Outcome.HELMET) {
            Injuries.addConcussion(m, ServerConfig.ZC_HELMET_CONCUSSION.get(), RANDOM.split(), MedicalSettings.get());
            target.level().playSound(null, target.getX(), target.getEyeY(), target.getZ(),
                    SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 1.3f);
            Medical.changed(target);
        }
    }

    private static void helmetStop(Pending p) {
        MedicalState m = Medical.state(p.target);
        if (m == null) return;
        Injuries.addConcussion(m, ServerConfig.ZC_HELMET_CONCUSSION.get(), RANDOM.split(), MedicalSettings.get());
        p.target.level().playSound(null, p.target.getX(), p.target.getEyeY(), p.target.getZ(),
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 1.3f);
        Medical.changed(p.target);
    }

    /** Доступ к броне по частям из перехвата урона. */
    private static final class DamageHandlerAccess {
        static float armor(LivingEntity target, BodyPart part, float amount) {
            if (amount <= 0) return 0;
            return DamageHandler.armorFor(target, part, amount);
        }
    }
}
