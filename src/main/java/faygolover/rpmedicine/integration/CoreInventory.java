package faygolover.rpmedicine.integration;

import faygolover.rpmedicine.core.Limbs;
import faygolover.rpcore.api.InventoryModifier;
import faygolover.rpcore.api.InventoryProvider.Part;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Physiology;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/**
 * Тело → инвентарь (RP Inventory через Core), таблица §6 плана RP Inventory:
 * <ul>
 *   <li>нет руки, которая держит вторую руку (и нет крюка) — вторая рука снята; нет обеих — ещё и хотбар 1 и слоты
 *   Curios рук ({@code inventory.curios_arms} в конфиге: повязка, руки, кольцо);</li>
 *   <li>нет обеих ног (без протезов) — сняты ячейки поножей и ботинок и слоты Curios ног
 *   ({@code inventory.curios_legs}: брюки, пояс, ноги, ступни);</li>
 *   <li>перелом руки второй руки без сильного обезболивания — вторая рука заморожена;</li>
 *   <li>руки не работают (переломы обеих, нокдаун, связан медициной или Cuffed) — хотбар и вторая рука заморожены.</li>
 * </ul>
 * Сторона второй руки — как в {@code EffectsApplier}: напротив ведущей руки из настроек игрока.
 */
public final class CoreInventory implements InventoryModifier {
    @Override
    public void apply(Player player, Changes ch) {
        MedicalState m = Medical.state(player);
        if (m == null) return;
        MedicalSettings s = MedicalSettings.get();
        BodyPart.Side off = player.getMainArm() == HumanoidArm.RIGHT ? BodyPart.Side.LEFT : BodyPart.Side.RIGHT;

        boolean offGone = Limbs.handGone(m, off);
        if (offGone) ch.close(Part.OFFHAND);
        if (offGone && Limbs.handGone(m, off.opposite())) {
            ch.limit(Part.HOTBAR, 1);
            for (String type : ServerConfig.INVENTORY_CURIOS_ARMS.get()) ch.limitCurios(type, 0);
        }
        if (Limbs.legGone(m, BodyPart.Side.LEFT) && Limbs.legGone(m, BodyPart.Side.RIGHT)) {
            ch.close(Part.LEGS);
            ch.close(Part.FEET);
            for (String type : ServerConfig.INVENTORY_CURIOS_LEGS.get()) ch.limitCurios(type, 0);
        }

        boolean masked = Physiology.analgesia(m, s) >= s.fractureMaskAnalgesia || m.adrenalineInjectionSeconds > 0;
        if (!offGone && Limbs.armUseless(m, off) && !masked) ch.freeze(Part.OFFHAND);
        MedicalData d = Medical.data(player);
        boolean armsDisabled = d != null && d.lastMods != null && d.lastMods.armsDisabled;
        if (armsDisabled || Integrations.cuffed(player)) {
            ch.freeze(Part.HOTBAR);
            ch.freeze(Part.OFFHAND);
        }
    }
}
