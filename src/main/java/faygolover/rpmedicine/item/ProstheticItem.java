package faygolover.rpmedicine.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import faygolover.rpmedicine.core.BodyPartState.Prosthesis;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Протез (ТЗ третьего этапа, п. 6.2): ставит медик на зажившую культю, снимается на панели. */
public class ProstheticItem extends MedicalItem {
    public final Prosthesis type;
    /** Деревянная нога в руке бьёт как деревянный топор: урон 7, скорость 0,8 (замечание 12.10). Копать ей нельзя. */
    private final Multimap<Attribute, AttributeModifier> club;

    public ProstheticItem(Prosthesis type, Properties props) {
        super(props);
        this.type = type;
        this.club = type != Prosthesis.PEG_LEG ? null : ImmutableMultimap.of(
                Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Peg leg", 6.0, AttributeModifier.Operation.ADDITION),
                Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Peg leg", -3.2, AttributeModifier.Operation.ADDITION));
    }

    @Override
    @SuppressWarnings("deprecation")
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return club != null && slot == EquipmentSlot.MAINHAND ? club : super.getDefaultAttributeModifiers(slot);
    }
}
