package faygolover.rpmedicine.integration.tacz;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import faygolover.rpmedicine.server.InteractionHandler;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Пули TaCZ (п. 3.4 ТЗ). Одно попадание TaCZ — два вызова урона (обычная и бронебойная доля), а
 * Zero Contact отменяет их и наносит свой урон заново. Поэтому урон пули копится за тик и
 * превращается в одну рану в конце тика. Исход (пробитие, плита, рикошет, шлем) определяется
 * сравнением урона до брони (событие TaCZ) и после (что дошло до цели), пока в Zero Contact нет
 * события с исходом. Хедшот считается один раз: множители TaCZ и Zero Contact остаются, свой не добавляем.
 */
public final class GunHits {
    private GunHits() {}

    private record Key(int bullet, int target) {}

    private static final class Pending {
        LivingEntity target;
        Entity shooter;
        float originalBase = -1;
        float originalMult = 1;
        boolean originalHeadshot;
        float finalBase = -1;
        boolean headshot;
        BodyPart part;
        float receivedArmorable;
        float receivedPiercing;
        boolean sawZc;
        ResourceLocation ammo;
        DamageSource src;
        ZcBallistic.Hit foreign;
    }

    private static final Map<Key, Pending> PENDING = new HashMap<>();
    private static final SplittableRandom RANDOM = new SplittableRandom();
    private static final ResourceLocation ZC_DAMAGE = new ResourceLocation("zerocontact", "zc_damage");

    /** До всех модов: исходный урон и хедшот TaCZ. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPreFirst(EntityHurtByGunEvent.Pre e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getHurtEntity() instanceof LivingEntity target) || !Medical.isPatient(target)) return;
        Pending p = PENDING.computeIfAbsent(new Key(e.getBullet().getId(), target.getId()), k -> new Pending());
        p.target = target;
        p.shooter = e.getAttacker();
        p.originalBase = e.getBaseAmount();
        p.originalMult = e.getHeadshotMultiplier();
        p.originalHeadshot = e.isHeadShot();
        if (e.getBullet() instanceof EntityKineticBullet b) p.ammo = b.getAmmoId();
    }

    /** После всех модов (Zero Contact меняет урон шлема здесь). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPreLast(EntityHurtByGunEvent.Pre e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getHurtEntity() instanceof LivingEntity target) || !Medical.isPatient(target)) return;
        Pending p = PENDING.get(new Key(e.getBullet().getId(), target.getId()));
        if (p == null) return;
        p.finalBase = e.getBaseAmount();
        p.headshot = e.isHeadShot();
        p.part = p.headshot ? BodyPart.HEAD : partFromBullet(target, e.getBullet());
    }

    /** Лежачий, несущий тело и человек с двумя сломанными руками не стреляют. */
    @SubscribeEvent
    public static void onShoot(GunShootEvent e) {
        if (e.getLogicalSide() != LogicalSide.SERVER || !(e.getShooter() instanceof ServerPlayer sp)) return;
        if (!InteractionHandler.canUseWeapons(sp)) e.setCanceled(true);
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
        if (src.typeHolder().is(ZC_DAMAGE)) p.sawZc = true;
        p.src = src;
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
                if (p.part == BodyPart.HEAD && Integrations.zeroContact() && ZcCompat.hasHelmet(p.target)) helmetStop(p);
                continue;
            }
            if (Integrations.zeroContact() && p.part != null && p.src != null) {
                // Чужая броня из ballistic_armor: урон заново, как у предметов Zero Contact (шлем — без множителя хедшота).
                float raw = p.part == BodyPart.HEAD && p.originalBase > 0 ? p.originalBase : received;
                ZcBallistic.Hit h = ZcBallistic.resolve(p.target, p.part, p.src, raw, p.shooter);
                if (h != null) {
                    p.foreign = h;
                    p.receivedArmorable = h.amount();
                    p.receivedPiercing = 0;
                    if (h.amount() <= 0) {
                        if (p.part == BodyPart.HEAD) helmetStop(p);
                        continue;
                    }
                }
            }
            apply(p);
        }
    }

    private enum Outcome { PENETRATION, PLATE, RICOCHET, HELMET }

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
        double penRatio = ServerConfig.ZC_PENETRATION_RATIO.get();
        if (p.foreign != null) {
            if (p.foreign.ricochet()) outcome = Outcome.RICOCHET;
            else if (p.foreign.stopped()) outcome = part == BodyPart.HEAD ? Outcome.HELMET : Outcome.PLATE;
        } else if (zc && part == BodyPart.HEAD && ZcCompat.hasHelmet(target) && p.originalBase > 0 && p.finalBase >= 0) {
            outcome = p.finalBase / p.originalBase >= penRatio ? Outcome.PENETRATION : Outcome.HELMET;
        } else if (zc && part != BodyPart.HEAD && p.sawZc && ZcCompat.hasBodyArmor(target) && p.originalBase > 0) {
            if (p.shooter != null && ZcCompat.ricochetAngle(target, p.shooter)) outcome = Outcome.RICOCHET;
            else outcome = amount / p.originalBase >= penRatio ? Outcome.PENETRATION : Outcome.PLATE;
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
        // Плита закрывает грудь и живот; попадание в конечность Zero Contact сейчас тоже гасит бронежилетом
        // (известное ограничение до ответа разработчика) — тогда ушиб на самой конечности.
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
