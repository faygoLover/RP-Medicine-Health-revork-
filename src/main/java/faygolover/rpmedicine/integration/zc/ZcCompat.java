package faygolover.rpmedicine.integration.zc;

import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.integration.tacz.GunHits;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.zerocontact.api.armor.HelmetInfoProvider;
import net.zerocontact.api.armor.ICombatArmorItem;
import net.zerocontact.events.HitProcessEvent;
import net.zerocontact.events.ResolveHitBodyPartEvent;

/**
 * Интеграция с Zero Contact build-79+ (код GPL, не копируем — только публичные события и интерфейсы).
 * Загружается и регистрируется на шине Forge, только если установлены TaCZ и Zero Contact.
 * Передаёт Zero Contact часть тела из {@code HitResolver} (чтобы бронежилет не закрывал конечности)
 * и забирает точный исход попадания ({@code NON_PEN}, {@code PEN}, {@code RICOCHET}) из {@link HitProcessEvent.Pre}.
 */
public final class ZcCompat {
    private ZcCompat() {}

    public static boolean hasHelmet(LivingEntity e) {
        var item = e.getItemBySlot(EquipmentSlot.HEAD).getItem();
        return item instanceof HelmetInfoProvider && item instanceof ICombatArmorItem;
    }

    /** Синхронизируем часть тела с Zero Contact: бронежилет закрывает торс, конечности остаются открытыми. */
    @SubscribeEvent
    public static void onResolveBodyPart(ResolveHitBodyPartEvent.Pre e) {
        LivingEntity target = e.getHurtEntity();
        Entity bullet = e.getBulletEntity();
        if (target == null || target.level().isClientSide || bullet == null || !Medical.isPatient(target)) return;
        boolean headshot = e.getHitPart() != null && e.getHitPart().hitPart() == ResolveHitBodyPartEvent.HitPartEnum.HEAD;
        BodyPart part = GunHits.resolvePartFromZc(target, bullet, e.getSource(), e.getHitPosition(), headshot);
        if (part == null) return;
        ResolveHitBodyPartEvent.HitPartEnum zcPart = switch (part.kind) {
            case HEAD -> ResolveHitBodyPartEvent.HitPartEnum.HEAD;
            case TORSO -> ResolveHitBodyPartEvent.HitPartEnum.TORSO;
            case ARM -> ResolveHitBodyPartEvent.HitPartEnum.ARM;
            case LEG, FOOT -> ResolveHitBodyPartEvent.HitPartEnum.LEG;
        };
        e.setHitPart(new ResolveHitBodyPartEvent.HitPart(zcPart, 1.0F));
    }

    /** Точный исход попадания по броне Zero Contact без гадания по доле урона и углу рикошета. */
    @SubscribeEvent
    public static void onHitProcess(HitProcessEvent.Pre e) {
        if (!(e.getHurtEntity() instanceof LivingEntity target) || target.level().isClientSide || !Medical.isPatient(target)) return;
        Entity bullet = e.getBulletEntity();
        if (bullet == null) return;
        HitProcessEvent.ZHitOutcome zc = e.getOutcome();
        if (zc == null || zc == HitProcessEvent.ZHitOutcome.NO_OUTCOME) return;
        GunHits.Outcome outcome = switch (zc) {
            case RICOCHET -> GunHits.Outcome.RICOCHET;
            case NON_PEN -> e.isHeadShot() ? GunHits.Outcome.HELMET : GunHits.Outcome.PLATE;
            case PEN, NO_ARMOR -> GunHits.Outcome.PENETRATION;
            default -> GunHits.Outcome.PENETRATION;
        };
        GunHits.recordZcOutcome(bullet.getId(), target.getId(), outcome);
    }
}
