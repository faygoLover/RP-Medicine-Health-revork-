package faygolover.rpmedicine.integration.zc;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.zerocontact.api.armor.ICombatArmorItem;
import net.zerocontact.caliber.damage.DamageProcessor;
import net.zerocontact.events.HitProcessEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Баллистика чужой брони (27.11). Zero Contact защищает только свои предметы, и пуля в бронежилет другого мода
 * проходила как в голое тело. Для предметов из {@code ballistic_armor} урон считает сам Zero Contact
 * ({@link DamageProcessor#getHurtAmount}, build-79: калибр, пробитие, рикошет по углу) с классом защиты и множителями
 * из конфига, как у его предметов. Калибр, которого Zero Contact не знает, броню не встречает (как и его предметы). Поножи и ботинки тоже закрывают свою часть (у Zero Contact таких нет). Защита держит {@code прочность}
 * попаданий, износ — в NBT предмета ({@link #WEAR}); изношенная не защищает.
 */
public final class ZcBallistic {
    private ZcBallistic() {}

    public static final String WEAR = "RpmBallisticWear";

    public record Spec(int cls, float ricochet, float penetrate, float blunt, int durability) {}

    /** Итог попадания: урон, рикошет, пулю остановили. */
    public record Hit(float amount, boolean ricochet, boolean stopped) {}

    private static List<? extends String> cachedList;
    private static Map<ResourceLocation, Spec> specs = Map.of();

    @Nullable
    public static Spec spec(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof ICombatArmorItem) return null;   // свои предметы ZC считает сам
        List<? extends String> l = ServerConfig.BALLISTIC_ARMOR.get();
        if (l != cachedList) {
            Map<ResourceLocation, Spec> m = new HashMap<>();
            for (String s : l) {
                try {
                    String[] kv = s.split("=", 2);
                    String[] v = kv[1].split(",");
                    m.put(new ResourceLocation(kv[0].trim()), new Spec(Integer.parseInt(v[0].trim()), Float.parseFloat(v[1].trim()),
                            Float.parseFloat(v[2].trim()), Float.parseFloat(v[3].trim()), Integer.parseInt(v[4].trim())));
                } catch (RuntimeException ignored) {
                    // кривая строка конфига — пропускаем
                }
            }
            specs = m;
            cachedList = l;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id == null ? null : specs.get(id);
    }

    public static EquipmentSlot slot(BodyPart part) {
        return switch (part.kind) {
            case HEAD -> EquipmentSlot.HEAD;
            case TORSO, ARM -> EquipmentSlot.CHEST;
            case LEG -> EquipmentSlot.LEGS;
            case FOOT -> EquipmentSlot.FEET;
        };
    }

    /**
     * Пуля в часть {@code part}, на которой надет предмет из списка: урон через Zero Contact и износ. Null — защиты нет
     * (часть не закрыта, предмет не из списка или изношен).
     */
    @Nullable
    public static Hit resolve(LivingEntity target, BodyPart part, DamageSource src, float raw, @Nullable Entity shooter) {
        ItemStack stack = target.getItemBySlot(slot(part));
        Spec sp = spec(stack);
        if (sp == null || src == null || raw <= 0) return null;
        int wear = stack.getOrCreateTag().getInt(WEAR);
        if (wear >= sp.durability()) return null;
        DamageProcessor.DamageCalcCtx c = DamageProcessor.getHurtAmount(target, src, raw, null, provider(sp), sp.cls());
        if (c.outcome() == HitProcessEvent.ZHitOutcome.NO_OUTCOME) return null;
        float amount = c.outputDamage();
        boolean ricochet = c.outcome() == HitProcessEvent.ZHitOutcome.RICOCHET;
        if (!(target instanceof Player p && p.getAbilities().instabuild)) stack.getOrCreateTag().putInt(WEAR, wear + 1);
        boolean stopped = c.outcome() == HitProcessEvent.ZHitOutcome.NON_PEN || amount < raw * ServerConfig.ZC_PENETRATION_RATIO.get();
        return new Hit(amount, ricochet, stopped);
    }

    private static ICombatArmorItem provider(Spec sp) {
        return new ICombatArmorItem() {
            @Override
            public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
                return ImmutableMultimap.of();
            }

            @Override
            public float generateRicochet() {
                return sp.ricochet();
            }

            @Override
            public float generatePenetrated() {
                return sp.penetrate();
            }

            @Override
            public float generateBlunt() {
                return sp.blunt();
            }

            @Override
            public int getAbsorb() {
                return sp.cls();
            }
        };
    }
}
