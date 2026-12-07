package faygolover.rpmedicine.registry;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.entity.CorpseEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.entity.VomitEntity;

/** Сущности: тело офлайн-игрока (заглушка, п. 5.5 ТЗ). */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, RpMedicine.MODID);

    public static final RegistryObject<EntityType<BodyStubEntity>> BODY_STUB = ENTITIES.register("body_stub",
            () -> EntityType.Builder.<BodyStubEntity>of(BodyStubEntity::new, MobCategory.MISC)
                    .sized(0.6f, 0.6f)
                    .clientTrackingRange(10)
                    .build("rpmedicine:body_stub"));

    /** Труп игрока: лежит, пока не уберёт ведущий. */
    public static final RegistryObject<EntityType<CorpseEntity>> CORPSE = ENTITIES.register("corpse",
            () -> EntityType.Builder.<CorpseEntity>of(CorpseEntity::new, MobCategory.MISC)
                    .sized(0.6f, 0.6f)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build("rpmedicine:corpse"));

    /** Лужа рвоты. */
    public static final RegistryObject<EntityType<VomitEntity>> VOMIT = ENTITIES.register("vomit",
            () -> EntityType.Builder.<VomitEntity>of(VomitEntity::new, MobCategory.MISC)
                    .sized(0.6f, 0.05f)
                    .clientTrackingRange(6)
                    .updateInterval(40)
                    .build("rpmedicine:vomit"));

    /** Инвалидное кресло и каталка (27.10.2026): один класс, разные модели. */
    public static final RegistryObject<EntityType<MedCartEntity>> WHEELCHAIR = cart("wheelchair", 0.8f, 1.4f);
    public static final RegistryObject<EntityType<MedCartEntity>> STRETCHER = cart("stretcher", 1.2f, 0.9f);

    /** Грузовая тележка (19.11.2026): модель dolly Doomsday Decoration, хитбокс 0,875 × 1,76 (AABB не вращается). */
    public static final RegistryObject<EntityType<MedCartEntity>> CARGO_CART = cart("cargo_cart", 0.875f, 1.76f);

    private static RegistryObject<EntityType<MedCartEntity>> cart(String name, float w, float h) {
        return ENTITIES.register(name, () -> EntityType.Builder.<MedCartEntity>of(MedCartEntity::new, MobCategory.MISC)
                .sized(w, h)
                .clientTrackingRange(10)
                .updateInterval(2)
                .build("rpmedicine:" + name));
    }

    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(BODY_STUB.get(), BodyStubEntity.createAttributes().build());
        event.put(CORPSE.get(), BodyStubEntity.createAttributes().build());
    }

    private ModEntities() {}
}
