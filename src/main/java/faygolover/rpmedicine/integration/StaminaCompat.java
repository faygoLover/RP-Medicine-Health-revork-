package faygolover.rpmedicine.integration;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.StaminaProvider;
import faygolover.rpmedicine.RpMedicine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Выносливость через розетку RP Core ({@link StaminaProvider}; ведёт её RP Stamina). Потолок и восстановление
 * меняются атрибутами ({@code EffectsApplier}, атрибуты — {@link RpCoreAPI#staminaAttribute}); здесь — расход на
 * переноску тела и прибавка от стимуляторов. Без мода выносливости ничего не делает.
 */
public final class StaminaCompat {
    private StaminaCompat() {}

    private static final ResourceLocation CARRY = new ResourceLocation(RpMedicine.MODID, "carry_body");
    private static final ResourceLocation STIMULANT = new ResourceLocation(RpMedicine.MODID, "stimulant");
    private static final ResourceLocation CART = new ResourceLocation(RpMedicine.MODID, "push_cart");
    private static final ResourceLocation SPIN = new ResourceLocation(RpMedicine.MODID, "spin_vomit");

    public static void consume(ServerPlayer sp, float amount) {
        StaminaProvider s = RpCoreAPI.stamina();
        if (s != null) s.spend(sp, amount, CARRY);
    }

    /** Везёт кресло или каталку. */
    public static void consumeCart(ServerPlayer sp, float amount) {
        StaminaProvider s = RpCoreAPI.stamina();
        if (s != null && amount > 0) s.spend(sp, amount, CART);
    }

    /** Минус доля от полной выносливости (рвота от кружения). */
    public static void spendFraction(ServerPlayer sp, float fraction) {
        StaminaProvider s = RpCoreAPI.stamina();
        if (s != null && fraction > 0) s.spend(sp, s.maxStamina(sp) * fraction, SPIN);
    }

    /** Сколько выносливости есть; без мода выносливости — −1. */
    public static float available(ServerPlayer sp) {
        StaminaProvider s = RpCoreAPI.stamina();
        return s == null ? -1f : s.stamina(sp);
    }

    public static boolean exhausted(ServerPlayer sp) {
        StaminaProvider s = RpCoreAPI.stamina();
        return s != null && s.exhausted(sp);
    }

    /** Трата с указанной причиной (свесился с уступа, поймал падающего). */
    public static void spend(ServerPlayer sp, float amount, ResourceLocation source) {
        StaminaProvider s = RpCoreAPI.stamina();
        if (s != null && amount > 0) s.spend(sp, amount, source);
    }

    public static void add(ServerPlayer sp, float amount) {
        StaminaProvider s = RpCoreAPI.stamina();
        if (s != null) s.restore(sp, amount, STIMULANT);
    }
}
