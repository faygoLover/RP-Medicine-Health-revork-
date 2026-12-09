package faygolover.rpmedicine.integration.zc;

import faygolover.rpcore.api.Worn;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.zerocontact.api.armor.HelmetInfoProvider;
import net.zerocontact.api.armor.ICombatArmorItem;
import net.zerocontact.api.armor.IEquipmentTypeTag;
import net.zerocontact.caliber.CaliberHelper;
import net.zerocontact.caliber.registry.CaliberRegistry;
import net.zerocontact.events.ResolveHitBodyPartEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Интеграция с Zero Contact build-79+ (код GPL не копируем — только публичные события и интерфейсы).
 * <p>
 * В новой системе (Вариант 1, docs/20_hit_design.md §12) Zero Contact выступает поставщиком предметов, плит и калибров,
 * а сам урон и износ считает RP Medicine: на {@link ResolveHitBodyPartEvent.Pre} для пациентов всегда отвечаем {@code ARM},
 * поэтому Zero Contact не меняет урон бронежилетом, не ломает плиту дважды и не играет свой звук.
 */
public final class ZcCompat {
    private ZcCompat() {}

    public record CaliberData(int penetrationClass, float fleshDamage, float defaultFleshDamage) {
        public double fleshFactor() {
            if (defaultFleshDamage <= 0.01f || fleshDamage <= 0.01f) return 1.0;
            return Math.max(0.5, Math.min(2.0, fleshDamage / defaultFleshDamage));
        }
    }

    public record ArmorLayer(
            int armorClass,
            double durabilityRatio,
            double penetrateMult,
            double bluntMult,
            boolean canRicochet,
            ItemStack wearTarget,
            @Nullable EquipmentSlot breakSlot,
            @Nullable String curiosSlot
    ) {
        public void applyWear(LivingEntity holder, int loss) {
            if (loss <= 0 || wearTarget.isEmpty()) return;
            if (holder instanceof Player p && p.getAbilities().instabuild) return;
            if (wearTarget.isDamageableItem()) {
                if (breakSlot != null) {
                    wearTarget.hurtAndBreak(loss, holder, e -> e.broadcastBreakEvent(breakSlot));
                } else {
                    int next = wearTarget.getDamageValue() + loss;
                    if (next >= wearTarget.getMaxDamage()) wearTarget.shrink(1);
                    else wearTarget.setDamageValue(next);
                    if (curiosSlot != null) Worn.touched(holder, curiosSlot);
                }
            }
        }
    }

    public static boolean isZcCombatItem(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ICombatArmorItem;
    }

    public static boolean hasHelmet(LivingEntity e) {
        var item = e.getItemBySlot(EquipmentSlot.HEAD).getItem();
        return item instanceof HelmetInfoProvider && item instanceof ICombatArmorItem ca && ca.getAbsorb() > 0;
    }

    /** Отключаем собственный расчёт брони в Zero Contact для пациентов RP Medicine, отвечая «рука». */
    @SubscribeEvent
    public static void onResolveBodyPart(ResolveHitBodyPartEvent.Pre e) {
        LivingEntity target = e.getHurtEntity();
        if (target == null || target.level().isClientSide || !Medical.isPatient(target)) return;
        e.setHitPart(new ResolveHitBodyPartEvent.HitPart(ResolveHitBodyPartEvent.HitPartEnum.ARM, 1.0F));
    }

    /** Чтение класса пробития и урона по плоти из реестра калибров Zero Contact. */
    @Nullable
    public static CaliberData caliberInfo(@Nullable ResourceLocation ammoId) {
        if (ammoId == null) return null;
        String id = ammoId.toString();
        CaliberHelper.Caliber found = null;
        CaliberHelper.Caliber base = null;
        for (Map.Entry<CaliberRegistry.CaliberKey, CaliberHelper.Caliber> en : CaliberRegistry.calibers().entrySet()) {
            if (id.equals(en.getKey().id())) {
                CaliberHelper.Caliber c = en.getValue();
                if (found == null) found = c;
                if ("default".equalsIgnoreCase(en.getKey().variant()) || base == null) base = c;
            }
        }
        if (found == null) return null;
        float baseFlesh = base != null ? base.fleshDamage() : found.fleshDamage();
        return new CaliberData(found.penetrationClass(), found.fleshDamage(), baseFlesh);
    }

    /**
     * Защита предметов Zero Contact на части {@code part} с учётом стороны удара ({@code frontHit}: передняя или задняя плита).
     */
    @Nullable
    public static ArmorLayer resolveArmor(LivingEntity target, BodyPart part, boolean frontHit) {
        if (part == BodyPart.HEAD) {
            ItemStack head = target.getItemBySlot(EquipmentSlot.HEAD);
            if (head.getItem() instanceof ICombatArmorItem ca && ca.getAbsorb() > 0) {
                double r = ratio(head);
                if (r > 0.0) {
                    return new ArmorLayer(ca.getAbsorb(), r, ca.generatePenetrated(), ca.generateBlunt(),
                            true, head, EquipmentSlot.HEAD, null);
                }
            }
            return null;
        }
        if (!part.isTorso()) return null;

        // 1. Вставленная передняя или задняя бронеплита в Curios (если надет плитник ZC).
        ItemStack chest = target.getItemBySlot(EquipmentSlot.CHEST);
        boolean isCarrier = chest.getItem() instanceof IEquipmentTypeTag;
        if (isCarrier) {
            String plateSlot = frontHit ? "zc_front_plate" : "zc_back_plate";
            ItemStack plate = Worn.first(target, plateSlot);
            if (plate.isEmpty()) {
                // Если в заднем слоте пусто, не подменяем передней: спина без задней плиты открыта (остаётся только основа жилета).
            } else if (plate.getItem() instanceof ICombatArmorItem pca && pca.getAbsorb() > 0) {
                double r = ratio(plate);
                if (r > 0.0) {
                    return new ArmorLayer(pca.getAbsorb(), r, pca.generatePenetrated(), pca.generateBlunt(),
                            true, plate, null, plateSlot);
                }
            }
        }

        // 2. Сам бронежилет ZC (цельный жилет или мягкая основа плитника с собственным классом > 0).
        if (chest.getItem() instanceof ICombatArmorItem vca && vca.getAbsorb() > 0) {
            double r = ratio(chest);
            if (r > 0.0) {
                boolean hard = vca.getAbsorb() >= 5;
                return new ArmorLayer(vca.getAbsorb(), r, vca.generatePenetrated(), vca.generateBlunt(),
                        hard, chest, EquipmentSlot.CHEST, null);
            }
        }
        return null;
    }

    private static double ratio(ItemStack stack) {
        if (stack.isEmpty()) return 0.0;
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return 1.0;
        int left = stack.getMaxDamage() - stack.getDamageValue();
        return left <= 0 ? 0.0 : Math.min(1.0, left / (double) stack.getMaxDamage());
    }
}
