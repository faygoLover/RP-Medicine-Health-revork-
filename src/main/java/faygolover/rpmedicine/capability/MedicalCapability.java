package faygolover.rpmedicine.capability;

import faygolover.rpcore.api.data.PlayerStore;
import faygolover.rpmedicine.ModSetup;
import faygolover.rpmedicine.RpMedicine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import org.jetbrains.annotations.Nullable;

/**
 * Медицинские данные игрока ({@link MedicalData}): capability и описание для RP Core. Хранение вместе с игроком и
 * копию при возрождении ведёт RP Core ({@link PlayerStore}); имя ветки в сохранении — прежнее,
 * {@code rpmedicine:medical}.
 * <p>
 * Вход и выход остаются подписками мода ({@code ModSetup.onLogin}, {@code onLogout}): там важен порядок — тело
 * вышедшего игрока возвращает ему состояние до первой отправки клиенту, кресло отпускается до заглушки.
 */
public final class MedicalCapability {
    private MedicalCapability() {}

    public static final Capability<MedicalData> MEDICAL = CapabilityManager.get(new CapabilityToken<>() {});
    private static final ResourceLocation KEY = new ResourceLocation(RpMedicine.MODID, "medical");
    /** Заполняется в {@link #register()}. */
    public static PlayerStore<MedicalData> STORE;

    /** Описать данные для RP Core. Вызывается из конструктора мода. */
    public static void register() {
        STORE = PlayerStore.of(KEY, MedicalData.class, MEDICAL, MedicalData::new)
                .save(MedicalData::save)
                .load(MedicalData::load)
                .clone(ModSetup::copyOnClone)
                .resync((sp, why) -> {
                    if (why == PlayerStore.Sync.RESPAWN) ModSetup.afterRespawn(sp);
                })
                .register();
    }

    /** Данные игрока или null (на клиенте у чужих игроков данных нет). */
    @Nullable
    public static MedicalData get(Player player) {
        return player.getCapability(MEDICAL).resolve().orElse(null);
    }
}
