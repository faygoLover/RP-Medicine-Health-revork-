package faygolover.rpmedicine.server;

import faygolover.rpcore.api.Consumables;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Substance;
import faygolover.rpmedicine.core.Substances;
import faygolover.rpmedicine.data.SubstanceRules;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import faygolover.rpcore.api.event.RpConsumeEvent;

/**
 * Дозы веществ от чужих модов (ТЗ третьего этапа, п. 9.1) по датапаку {@code substances}: допитый
 * предмет (Brewery, Vinery, Herbal Brews), ПКМ предметом (сигареты The Dirty Stuff), наложенный эффект
 * (никотин Tobacconist). Тяга при ломке — сообщениями.
 */
public final class SubstanceService {
    private SubstanceService() {}

    private static final SplittableRandom RANDOM = new SplittableRandom();
    /** Последняя доза вещества у игрока (игровой тик) — для перезарядки повторных событий. */
    private static final Map<UUID, long[]> LAST = new HashMap<>();
    /** Последнее сообщение о тяге. */
    private static final Map<UUID, Long> CRAVING = new HashMap<>();

    /** Съел или выпил долю (RP Core: укус, глоток или целиком) — доза веществ этой долей. */
    public static void onConsume(RpConsumeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || e.fraction() <= 0) return;
        if (core(sp, Consumables.forItem(e.stack()), e.fraction())) return;
        SubstanceRules.Entry rule = SubstanceRules.forItem(ForgeRegistries.ITEMS.getKey(e.stack().getItem()));
        if (rule != null && e.fraction() < 1) rule = new SubstanceRules.Entry(rule.substance(), rule.amount() * e.fraction(), rule.cooldownSeconds());
        dose(sp, rule);
    }

    public static void onRightClick(PlayerInteractEvent.RightClickItem e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        if (!core(sp, Consumables.forClick(e.getItemStack().getItem()), 1))
            dose(sp, SubstanceRules.forClick(ForgeRegistries.ITEMS.getKey(e.getItemStack().getItem())));
    }

    public static void onEffectAdded(MobEffectEvent.Added e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        // Уровень эффекта (у Tobacconist — крепость и качество табака) — доза больше: +50 % за уровень.
        int amp = Math.max(0, e.getEffectInstance().getAmplifier());
        if (core(sp, Consumables.forEffect(e.getEffectInstance().getEffect()), 1 + 0.5 * amp)) return;
        SubstanceRules.Entry rule = SubstanceRules.forEffect(ForgeRegistries.MOB_EFFECTS.getKey(e.getEffectInstance().getEffect()));
        if (rule != null && amp > 0) rule = new SubstanceRules.Entry(rule.substance(), rule.amount() * (1 + 0.5 * amp), rule.cooldownSeconds());
        dose(sp, rule);
    }

    /** Общая база RP Core: одно и то же может дать несколько веществ (кофе с коньяком). false — в базе нет веществ. */
    private static boolean core(ServerPlayer sp, Consumables.Entry c, double scale) {
        if (c == null || !c.hasSubstance()) return false;
        if (c.caffeine() > 0) dose(sp, new SubstanceRules.Entry(Substance.CAFFEINE, c.caffeine() * scale, c.cooldownSeconds()));
        if (c.alcohol() > 0) dose(sp, new SubstanceRules.Entry(Substance.ALCOHOL, c.alcohol() * scale, c.cooldownSeconds()));
        if (c.nicotine() > 0) dose(sp, new SubstanceRules.Entry(Substance.NICOTINE, c.nicotine() * scale, c.cooldownSeconds()));
        return true;
    }

    private static void dose(ServerPlayer sp, SubstanceRules.Entry e) {
        if (e == null) return;
        MedicalState m = Medical.state(sp);
        if (m == null) return;
        long now = sp.serverLevel().getGameTime();
        long[] last = LAST.computeIfAbsent(sp.getUUID(), k -> new long[Substance.VALUES.length]);
        int i = e.substance().ordinal();
        if (e.cooldownSeconds() > 0 && last[i] != 0 && now - last[i] < e.cooldownSeconds() * 20) return;
        last[i] = now;
        Substances.dose(m, e.substance(), e.amount(), Medical.traits(sp), RANDOM.split(), MedicalSettings.get());
        Medical.changed(sp);
    }

    /** Раз в несколько минут ломка напоминает о себе; после острой фазы — тяга, реже. */
    public static void tick(ServerPlayer sp, MedicalState m) {
        MedicalSettings s = MedicalSettings.get();
        long now = sp.serverLevel().getGameTime();
        Long last = CRAVING.get(sp.getUUID());
        if (last != null && now - last < 20 * 240) return;
        for (Substance x : Substance.VALUES) {
            String key;
            if (Substances.withdrawal(m, x, s)) key = "rpmedicine.craving.";
            else if (Substances.craving(m, x, s) && (last == null || now - last >= 20 * 900)) key = "rpmedicine.craving_late.";
            else continue;
            CRAVING.put(sp.getUUID(), now);
            // Три варианта на вещество и фазу: 0 — основной ключ, 1 и 2 — «.1», «.2».
            int v = RANDOM.nextInt(3);
            sp.displayClientMessage(Component.translatable(key + x.id + (v == 0 ? "" : "." + v))
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
    }

    public static void forget(ServerPlayer sp) {
        LAST.remove(sp.getUUID());
        CRAVING.remove(sp.getUUID());
    }
}
