package faygolover.rpmedicine.server;

import com.google.common.collect.Multimap;
import faygolover.rpcore.api.hitbox.BoxHit;
import faygolover.rpcore.api.hitbox.Obb;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.Ballistics;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.data.ArmorRules;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.zc.ZcCompat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Единый резолвер защиты брони на части тела (docs/20_hit_design.md §5, §9):
 * объединяет предметы и бронеплиты Zero Contact, датапак {@link ArmorRules} (Marbled's Arsenal и др.)
 * и прочую/ванильную броню с расчётом класса из очков защиты. Одежда с 0 очков имеет класс 0.
 */
public final class ArmorProtection {
    private ArmorProtection() {}

    public record Layer(
            int armorClass,
            double durabilityRatio,
            double penetrateMult,
            double bluntMult,
            boolean canRicochet,
            Consumer<Integer> wearConsumer
    ) {
        public static final Layer NONE = new Layer(0, 0.0, 1.0, 1.0, false, loss -> {});
    }

    /**
     * Определяет защиту на части тела {@code part} с учётом стороны удара, открытого лица/шеи и настройки
     * {@code helmet_protects_full_head}.
     */
    public static Layer resolve(LivingEntity target, BodyPart part, @Nullable BoxHit boxHit, @Nullable Entity attacker) {
        boolean frontHit = boxHit == null || boxHit.localZ() >= -0.05;
        if (part == BodyPart.HEAD && !isHeadCoveredByHelmet(boxHit, attacker)) {
            return Layer.NONE;
        }

        // 1. Предметы и плиты Zero Contact.
        if (Integrations.zeroContact()) {
            ZcCompat.ArmorLayer zc = ZcCompat.resolveArmor(target, part, frontHit);
            if (zc != null && zc.armorClass() > 0 && zc.durabilityRatio() > 0.0) {
                return new Layer(zc.armorClass(), zc.durabilityRatio(), zc.penetrateMult(), zc.bluntMult(),
                        zc.canRicochet(), loss -> zc.applyWear(target, loss));
            }
            // Если надет сам предмет ZC с классом 0 (кепка, балаклава, пустой плитник без плит) — ванильным фолбэком не перекрываем.
            EquipmentSlot slot = ArmorRules.slotForPart(part);
            if (ZcCompat.isZcCombatItem(target.getItemBySlot(slot))) {
                return Layer.NONE;
            }
        }

        // 2. Единый датапак ArmorRules (+ оверрайд ballistic_armor).
        EquipmentSlot slot = ArmorRules.slotForPart(part);
        ItemStack stack = target.getItemBySlot(slot);
        if (stack.isEmpty()) return Layer.NONE;

        ArmorRules.Spec spec = ArmorRules.INSTANCE.find(stack);
        if (spec != null) {
            if (spec.armorClass() <= 0 || !spec.covers(part)) return Layer.NONE;
            double r = ArmorRules.durabilityRatio(stack, spec, part);
            if (r <= 0.0) return Layer.NONE;
            return new Layer(spec.armorClass(), r, spec.penetrateMult(), spec.bluntMult(), spec.canRicochet(),
                    loss -> ArmorRules.addZoneWear(target, stack, spec, part, Math.max(1, loss)));
        }

        // 3. Остальная / ванильная броня: класс из очков брони этого предмета (одежда без очков = 0).
        // Нагрудник без записи в ArmorRules закрывает торс и плечи, но не предплечья и кисти.
        if (part == BodyPart.RIGHT_FOREARM || part == BodyPart.LEFT_FOREARM
                || part == BodyPart.RIGHT_HAND || part == BodyPart.LEFT_HAND) {
            return Layer.NONE;
        }
        double[] stats = itemArmorAndToughness(stack, slot);
        if (stats[0] <= 0.0) return Layer.NONE;
        double chestEq = toChestEquivalent(stats[0], slot);
        int cls = Ballistics.vanillaArmorClass(chestEq, stats[1]);
        if (cls <= 0) return Layer.NONE;
        double r = vanillaDurabilityRatio(stack);
        if (r <= 0.0) return Layer.NONE;
        boolean hard = cls >= 4;
        double penMult = Math.max(0.75, 1.0 - cls * 0.02);
        double bluntMult = hard ? 0.42 : 0.55;
        return new Layer(cls, r, penMult, bluntMult, hard, loss -> damageVanillaStack(target, stack, slot, loss));
    }

    /** Проверка защиты головы с учётом {@code helmet_protects_full_head} и {@code helmet_protect_face_from_mobs}. */
    private static boolean isHeadCoveredByHelmet(@Nullable BoxHit boxHit, @Nullable Entity attacker) {
        boolean full = !ServerConfig.SPEC.isLoaded() || ServerConfig.HELMET_PROTECTS_FULL_HEAD.get();
        if (full) return true;
        if (attacker instanceof Mob && ServerConfig.HELMET_PROTECT_FACE_FROM_MOBS.get()) return true;
        if (boxHit == null) return true;
        // Когда защита всей головы выключена: шея и нижняя лицевая часть спереди открыты (если нет отдельного забрала).
        if (boxHit.neckHit()) return false;
        return !(boxHit.face() == Obb.Face.FRONT && boxHit.localY() < 0.20);
    }

    private static double[] itemArmorAndToughness(ItemStack stack, EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> map = stack.getAttributeModifiers(slot);
        double armor = sumAdditions(map.get(Attributes.ARMOR));
        double tough = sumAdditions(map.get(Attributes.ARMOR_TOUGHNESS));
        return new double[]{armor, tough};
    }

    private static double sumAdditions(Iterable<AttributeModifier> mods) {
        double sum = 0.0;
        for (AttributeModifier m : mods) {
            if (m.getOperation() == AttributeModifier.Operation.ADDITION) sum += m.getAmount();
        }
        return sum;
    }

    /** Приводит очки предмета слота к масштабу нагрудника (шлем ×8/3, поножи ×8/6, ботинки ×8/3). */
    private static double toChestEquivalent(double slotArmor, EquipmentSlot slot) {
        return switch (slot) {
            case HEAD, FEET -> slotArmor * (8.0 / 3.0);
            case LEGS -> slotArmor * (8.0 / 6.0);
            default -> slotArmor;
        };
    }

    private static double vanillaDurabilityRatio(ItemStack stack) {
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return 1.0;
        int left = stack.getMaxDamage() - stack.getDamageValue();
        return left <= 0 ? 0.0 : Math.min(1.0, left / (double) stack.getMaxDamage());
    }

    private static void damageVanillaStack(LivingEntity target, ItemStack stack, EquipmentSlot slot, int loss) {
        if (!stack.isDamageableItem() || loss <= 0) return;
        if (target instanceof Player p && p.getAbilities().instabuild) return;
        stack.hurtAndBreak(loss, target, e -> e.broadcastBreakEvent(slot));
    }
}
