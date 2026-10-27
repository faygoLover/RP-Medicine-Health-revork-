package faygolover.rpmedicine.registry;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.entity.BodyStubEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Сущности: тело офлайн-игрока (заглушка, п. 5.5 ТЗ). */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, RpMedicine.MODID);

    public static final RegistryObject<EntityType<BodyStubEntity>> BODY_STUB = ENTITIES.register("body_stub",
            () -> EntityType.Builder.<BodyStubEntity>of(BodyStubEntity::new, MobCategory.MISC)
                    .sized(0.6f, 0.6f)
                    .clientTrackingRange(10)
                    .build("rpmedicine:body_stub"));

    /** Лужа рвоты. */
    public static final RegistryObject<EntityType<faygolover.rpmedicine.entity.VomitEntity>> VOMIT = ENTITIES.register("vomit",
            () -> EntityType.Builder.<faygolover.rpmedicine.entity.VomitEntity>of(faygolover.rpmedicine.entity.VomitEntity::new, MobCategory.MISC)
                    .sized(0.6f, 0.05f)
                    .clientTrackingRange(6)
                    .updateInterval(40)
                    .build("rpmedicine:vomit"));

    /** Инвалидное кресло и каталка (27.10.2026): один класс, разные модели. */
    public static final RegistryObject<EntityType<faygolover.rpmedicine.entity.MedCartEntity>> WHEELCHAIR = cart("wheelchair", 0.8f, 1.4f);
    public static final RegistryObject<EntityType<faygolover.rpmedicine.entity.MedCartEntity>> STRETCHER = cart("stretcher", 1.2f, 0.9f);

    private static RegistryObject<EntityType<faygolover.rpmedicine.entity.MedCartEntity>> cart(String name, float w, float h) {
        return ENTITIES.register(name, () -> EntityType.Builder.<faygolover.rpmedicine.entity.MedCartEntity>of(faygolover.rpmedicine.entity.MedCartEntity::new, MobCategory.MISC)
                .sized(w, h)
                .clientTrackingRange(10)
                .updateInterval(2)
                .build("rpmedicine:" + name));
    }

    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(BODY_STUB.get(), BodyStubEntity.createAttributes().build());
    }

    private ModEntities() {}
}
