package faygolover.rpmedicine.registry;

import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.item.GmScannerItem;
import faygolover.rpmedicine.item.MedicalContainerItem;
import faygolover.rpmedicine.item.Dosing;
import faygolover.rpmedicine.item.MedicalItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.item.BloodBagItem;
import faygolover.rpmedicine.item.BodyBagItem;
import faygolover.rpmedicine.item.BloodSampleItem;
import faygolover.rpmedicine.item.BloodTypeTestItem;
import faygolover.rpmedicine.item.ChlorhexidineItem;
import faygolover.rpmedicine.item.CyanideCapsuleItem;
import faygolover.rpmedicine.item.FilledSyringeItem;
import faygolover.rpmedicine.item.GeoBlockItem;
import faygolover.rpmedicine.item.LabReportItem;
import faygolover.rpmedicine.item.MedCartItem;
import faygolover.rpmedicine.item.MedcardItem;
import faygolover.rpmedicine.item.OrganItem;
import faygolover.rpmedicine.item.ProstheticItem;
import faygolover.rpmedicine.item.SeveredLimbItem;
import faygolover.rpmedicine.item.SurgicalInstrumentItem;
import faygolover.rpmedicine.item.SurgicalMaskItem;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/** Предметы первого этапа (п. 6.2 ТЗ). Пока только из креатива. */
public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RpMedicine.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RpMedicine.MODID);

    private static final List<RegistryObject<? extends Item>> ALL = new ArrayList<>();

    public static final RegistryObject<Item> BANDAGE = medical("bandage", 16);
    public static final RegistryObject<Item> PRESSURE_DRESSING = medical("pressure_dressing", 8);
    public static final RegistryObject<Item> HEMOSTATIC_GAUZE = medical("hemostatic_gauze", 8);
    public static final RegistryObject<Item> TOURNIQUET = medical("tourniquet", 4);
    public static final RegistryObject<Item> ESMARCH = medical("esmarch", 8);
    public static final RegistryObject<Item> SPLINT = medical("splint", 4);
    public static final RegistryObject<Item> OCCLUSIVE_DRESSING = medical("occlusive_dressing", 8);
    public static final RegistryObject<Item> DECOMPRESSION_NEEDLE = medical("decompression_needle", 8);
    public static final RegistryObject<Item> PAINKILLERS = medical("painkillers", 16);
    /** Ингалятор: 10 вдохов (особенность «Астматик», 0.7.0). */
    public static final RegistryObject<Item> INHALER = tool("inhaler", () -> new MedicalItem(new Item.Properties().durability(10)));
    public static final RegistryObject<Item> MORPHINE = pen("morphine");
    public static final RegistryObject<Item> ADRENALINE = pen("adrenaline");
    public static final RegistryObject<Item> TXA = pen("txa");
    public static final RegistryObject<Item> STABILIZATION_KIT = medical("stabilization_kit", 4);
    public static final RegistryObject<Item> SALINE = medical("saline", 4);
    /** Венозный катетер: через него капает со стойки (замечание 35). */
    public static final RegistryObject<Item> IV_CATHETER = medical("iv_catheter", 16);
    /** Опустевший пакет капельницы — мусор (решения, п. 1.16). */
    public static final RegistryObject<Item> USED_IV_BAG = medical("used_iv_bag", 16);
    /** Мешок для трупов: упаковать пустой труп и переносить как предмет. */
    public static final RegistryObject<Item> BODY_BAG = tool("body_bag", () -> new BodyBagItem(new Item.Properties().stacksTo(16)));
    // Предметы медицины LR Tactical (LesRaisins Studio) — их модели и анимации, наши эффекты (замечание 06.10, посмотреть).
    public static final RegistryObject<Item> LR_AI2 = medical("lr_ai2", 1);
    public static final RegistryObject<Item> LR_CMS = medical("lr_cms", 1);
    public static final RegistryObject<Item> LR_SURV12 = medical("lr_surv12", 1);
    public static final RegistryObject<Item> LR_GOLDENSTAR = medical("lr_goldenstar", 4);
    public static final RegistryObject<Item> LR_VASELINE = medical("lr_vaseline", 4);
    public static final RegistryObject<Item> LR_IBUPROFEN = medical("lr_ibuprofen", 16);
    public static final RegistryObject<Item> LR_AMOXYCILLIN = medical("lr_amoxycillin", 16);
    /** Капсула с цианидом (замечание 9): раскусить — настоящая смерть через минуту. */
    public static final RegistryObject<Item> CYANIDE_CAPSULE = tool("cyanide_capsule", () -> new CyanideCapsuleItem(new Item.Properties().stacksTo(16)));
    /** Бланк анализа крови (замечание 06.10). */
    public static final RegistryObject<Item> LAB_REPORT = tool("lab_report", () -> new LabReportItem(new Item.Properties().stacksTo(1)));
    // Мебель госпиталя — свои блоки (решения, п. 1.16).
    public static final RegistryObject<Item> HOSPITAL_BED = block("hospital_bed", ModBlocks.HOSPITAL_BED, false);
    public static final RegistryObject<Item> OPERATING_TABLE = block("operating_table", ModBlocks.OPERATING_TABLE, false);
    public static final RegistryObject<Item> VITALS_MONITOR = block("vitals_monitor", ModBlocks.VITALS_MONITOR, false);
    public static final RegistryObject<Item> MEDICINE_CABINET = block("medicine_cabinet", ModBlocks.MEDICINE_CABINET, true);
    public static final RegistryObject<Item> MEDICINE_CRATE = block("medicine_crate", ModBlocks.MEDICINE_CRATE, true);
    public static final RegistryObject<Item> STERILIZER = block("sterilizer", ModBlocks.STERILIZER, true);
    public static final RegistryObject<Item> LAB_TABLE = block("lab_table", ModBlocks.LAB_TABLE, true);
    public static final RegistryObject<Item> THERMOSTAT = block("thermostat", ModBlocks.THERMOSTAT, false);
    public static final RegistryObject<Item> OXYGEN_TANK = block("oxygen_tank", ModBlocks.OXYGEN_TANK, false);

    private static RegistryObject<Item> block(String name, RegistryObject<Block> b, boolean geo) {
        return tool(name, () -> geo ? new GeoBlockItem(b.get(), new Item.Properties())
                : new BlockItem(b.get(), new Item.Properties()));
    }

    /** Хирургическая лампа (потолок) и кресло с каталкой (сущности, 27.10.2026). */
    public static final RegistryObject<Item> SURGICAL_LAMP = block("surgical_lamp", ModBlocks.SURGICAL_LAMP, false);
    public static final RegistryObject<Item> WHEELCHAIR = tool("wheelchair", () -> new MedCartItem(new Item.Properties().stacksTo(1), ModEntities.WHEELCHAIR));
    public static final RegistryObject<Item> STRETCHER = tool("stretcher", () -> new MedCartItem(new Item.Properties().stacksTo(1), ModEntities.STRETCHER));
    /** Грузовая тележка: толкают за ручки, инвентарь на 27 слотов (19.11.2026). */
    public static final RegistryObject<Item> CARGO_CART = tool("cargo_cart", () -> new MedCartItem(new Item.Properties().stacksTo(1), ModEntities.CARGO_CART));

    /** Стойка капельницы — свой блок. */
    public static final RegistryObject<Item> IV_STAND = tool("iv_stand", () -> new BlockItem(ModBlocks.IV_STAND.get(), new Item.Properties()));
    public static final RegistryObject<Item> AMMONIA = medical("ammonia", 16);
    public static final RegistryObject<Item> AIRWAY = medical("airway", 8);
    public static final RegistryObject<Item> AMBU_BAG = tool("ambu_bag", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> DEFIBRILLATOR = tool("defibrillator", () -> new MedicalItem(new Item.Properties().durability(10)));
    public static final RegistryObject<Item> PULSE_OXIMETER = tool("pulse_oximeter", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> TONOMETER = tool("tonometer", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MEDICAL_POUCH = tool("medical_pouch", () -> new MedicalContainerItem(new Item.Properties().stacksTo(1), 6, false));
    public static final RegistryObject<Item> FIRST_AID_KIT = tool("first_aid_kit", () -> new MedicalContainerItem(new Item.Properties().stacksTo(1), 12, true));
    // Второй этап
    public static final RegistryObject<Item> EMPTY_BLOOD_BAG = medical("empty_blood_bag", 16);
    public static final RegistryObject<Item> BLOOD_BAG = tool("blood_bag", () -> new BloodBagItem(new Item.Properties().stacksTo(1)));
    // Препараты (датапак drugs)
    public static final RegistryObject<Item> PARACETAMOL = pills("paracetamol");
    public static final RegistryObject<Item> IBUPROFEN = pills("ibuprofen");
    public static final RegistryObject<Item> HALOPERIDOL = pills("haloperidol");
    public static final RegistryObject<Item> NITRAZEPAM = pills("nitrazepam");
    public static final RegistryObject<Item> KETOROLAC = pen("ketorolac");
    public static final RegistryObject<Item> TRAMADOL = pills("tramadol");
    public static final RegistryObject<Item> NALOXONE = pen("naloxone");
    public static final RegistryObject<Item> AMOXICILLIN = pills("amoxicillin");
    public static final RegistryObject<Item> CEFTRIAXONE = vial("ceftriaxone");
    public static final RegistryObject<Item> DIAZEPAM = pen("diazepam");
    public static final RegistryObject<Item> NOREPINEPHRINE = vial("norepinephrine");
    public static final RegistryObject<Item> ATROPINE = pen("atropine");
    public static final RegistryObject<Item> ANTISEPTIC = tool("antiseptic", () -> new MedicalItem(new Item.Properties().durability(20)));
    /** Хлоргексидин 0,2 % (руки), 0,5 % (кожа), концентрат 20 % (замечание 09.10, И9); 0,05 % — ANTISEPTIC. */
    public static final RegistryObject<Item> CHLORHEXIDINE_HANDS = tool("chlorhexidine_hands", () -> new ChlorhexidineItem(
            new Item.Properties().durability(20), ChlorhexidineItem.Kind.HANDS));
    public static final RegistryObject<Item> CHLORHEXIDINE_SKIN = tool("chlorhexidine_skin", () -> new ChlorhexidineItem(
            new Item.Properties().durability(20), ChlorhexidineItem.Kind.SKIN));
    public static final RegistryObject<Item> CHLORHEXIDINE_CONCENTRATE = tool("chlorhexidine_concentrate", () -> new ChlorhexidineItem(
            new Item.Properties().stacksTo(16), ChlorhexidineItem.Kind.CONCENTRATE));
    public static final RegistryObject<Item> ANTIBIOTIC_OINTMENT = tool("antibiotic_ointment", () -> new MedicalItem(new Item.Properties().durability(10)));
    /** Ушибы и забитые мышцы (запрос 08.12): помогают, но не лечат сразу. */
    public static final RegistryObject<Item> COLD_PACK = medical("cold_pack", 16);
    public static final RegistryObject<Item> WARMING_OINTMENT = tool("warming_ointment", () -> new MedicalItem(new Item.Properties().durability(10)));
    // Диагностика
    public static final RegistryObject<Item> STETHOSCOPE = tool("stethoscope", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> THERMOMETER = tool("thermometer", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PORTABLE_SCANNER = tool("portable_scanner", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> HEMOANALYZER = tool("hemoanalyzer", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> LANCET = medical("lancet", 32);
    public static final RegistryObject<Item> TEST_TUBE = medical("test_tube", 16);
    /** Пустой шприц: с ним медик (4+) сам выбирает дозу препарата для укола или капельницы. */
    public static final RegistryObject<Item> SYRINGE = medical("syringe", 16);
    public static final RegistryObject<Item> BLOOD_DRAW_SYRINGE = medical("blood_draw_syringe", 16);
    /** Использованные: стерилизатор возвращает чистыми (замечание 42). */
    public static final RegistryObject<Item> DIRTY_SYRINGE = medical("dirty_syringe", 16);
    public static final RegistryObject<Item> DIRTY_TEST_TUBE = medical("dirty_test_tube", 16);
    /** Пустая шприц-ручка — на выброс. */
    public static final RegistryObject<Item> USED_PEN = medical("used_pen", 16);
    /** Регенератин (П11): редкая одноразовая шприц-ручка без делений — следы травм части −30 %. */
    public static final RegistryObject<Item> REGENERINE = medical("regenerine", 1);
    /** Боевые стимуляторы (docs/14_combat_stims.md, запрос 26.11): одноразовые ручки, действие — датапак {@code drugs}. */
    public static final List<String> STIM_IDS = List.of("stim_propitol", "stim_st1", "stim_st6", "stim_sgustin", "stim_agf1",
            "stim_perftoran", "stim_l1", "stim_meldonium", "stim_trimafen", "stim_3b", "stim_2a2", "stim_mule", "stim_p22",
            "stim_p16", "stim_regenerat", "stim_st9", "stim_st12", "stim_obdolbos");
    public static final List<RegistryObject<Item>> STIMS = STIM_IDS.stream().map(id -> medical(id, 4)).toList();

    public static boolean isStim(ItemStack st) {
        var id = ForgeRegistries.ITEMS.getKey(st.getItem());
        return id != null && id.getNamespace().equals(RpMedicine.MODID) && id.getPath().startsWith("stim_");
    }
    /** Шприц, набранный из флакона: препарат и мл в NBT (решения, п. 1.16). */
    public static final RegistryObject<Item> FILLED_SYRINGE = tool("filled_syringe",
            () -> new FilledSyringeItem(new Item.Properties().stacksTo(1)));

    /** Шприц-ручки и флаконы (решение 06.10): ручка колет сама, флакон — через многоразовый шприц. */
    public static final Set<String> PEN_IDS = Set.of("adrenaline", "morphine", "txa", "ketorolac", "naloxone", "diazepam", "atropine", "insulin", "cyclosporine");
    public static final Set<String> VIAL_IDS = Set.of("ceftriaxone", "propofol", "norepinephrine", "lidocaine", "ketamine",
            "iv_glucose", "iv_amino_acids", "iv_lipids", "iv_vitamins");

    public static boolean isPen(ItemStack st) {
        var id = ForgeRegistries.ITEMS.getKey(st.getItem());
        return id != null && id.getNamespace().equals(RpMedicine.MODID) && PEN_IDS.contains(id.getPath());
    }

    /** Сколько стандартных доз осталось в ручке или флаконе (мл / мл на дозу, {@link Dosing}). */
    public static double remainingDoses(ItemStack st) {
        return remainingMl(st) / mlPerDose(st);
    }

    /** Мл в стандартной дозе этой ручки или флакона (1 — у остальных). */
    public static double mlPerDose(ItemStack st) {
        var id = ForgeRegistries.ITEMS.getKey(st.getItem());
        return id == null ? 1.0 : Dosing.mlPerDose(id.getPath());
    }

    /** Отметка: остаток уже в новых мл (26.11). Начатая ручка без неё — старая, 1 мл = 1 доза. */
    private static final String DOSE_V = "RpmDoseV";

    @org.jetbrains.annotations.Nullable
    private static Dosing.Spec legacySpec(ItemStack st) {
        if (!st.isDamageableItem() || st.getDamageValue() <= 0) return null;
        var id = ForgeRegistries.ITEMS.getKey(st.getItem());
        Dosing.Spec sp = id == null || !id.getNamespace().equals(RpMedicine.MODID) ? null : Dosing.spec(id.getPath());
        if (sp == null || !sp.migrates()) return null;
        var tag = st.getTag();
        return tag != null && tag.contains(DOSE_V) ? null : sp;
    }

    /** Начатая ручка или флакон до 26.11 — ещё не пересчитаны в новые мл. */
    public static boolean needsDoseMigration(ItemStack st) {
        return legacySpec(st) != null;
    }

    /** Сколько мл осталось; у начатой старой ручки — те же дозы в новых мл. */
    public static double remainingMl(ItemStack st) {
        if (!st.isDamageableItem()) return 0;
        Dosing.Spec old = legacySpec(st);
        if (old != null) return Math.max(0, old.oldVolumeMl() * 10 - st.getDamageValue()) / 10.0 * old.mlPerDose();
        return (st.getMaxDamage() - st.getDamageValue()) / 10.0;
    }

    /** Перед тратой: старый остаток перевести в новые мл и отметить ручку. */
    public static void normalizeDoses(ItemStack st) {
        if (!st.isDamageableItem() || !(isPen(st) || isVial(st))) return;
        Dosing.Spec old = legacySpec(st);
        if (old != null) {
            int left = (int) Math.round(remainingMl(st) * 10);
            st.setDamageValue(Math.max(0, Math.min(st.getMaxDamage() - 1, st.getMaxDamage() - left)));
        }
        st.getOrCreateTag().putBoolean(DOSE_V, true);
    }

    public static boolean isVial(ItemStack st) {
        var id = ForgeRegistries.ITEMS.getKey(st.getItem());
        return id != null && id.getNamespace().equals(RpMedicine.MODID) && VIAL_IDS.contains(id.getPath());
    }
    public static final RegistryObject<Item> BLOOD_SAMPLE = tool("blood_sample", () -> new BloodSampleItem(new Item.Properties().stacksTo(1)));
    // Экспресс-тест группы крови (Ж15, 03.11).
    public static final RegistryObject<Item> BLOOD_TYPE_TEST = tool("blood_type_test", () -> new BloodTypeTestItem(new Item.Properties().stacksTo(16)));
    // Пули, швы (второй этап, п. 8)
    public static final RegistryObject<Item> SURGICAL_TWEEZERS = tool("surgical_tweezers", () -> new SurgicalInstrumentItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SUTURE_KIT = tool("suture_kit", () -> new MedicalItem(new Item.Properties().durability(5)));
    public static final RegistryObject<Item> SCISSORS = tool("scissors", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    // Третий этап: анестезия (п. 3)
    public static final RegistryObject<Item> LIDOCAINE = vial("lidocaine");
    public static final RegistryObject<Item> KETAMINE = vial("ketamine");
    public static final RegistryObject<Item> PROPOFOL = vial("propofol");
    /** Внутривенное питание (RP Culinary): добавки в пакет физраствора на стойке. */
    public static final RegistryObject<Item> IV_GLUCOSE = vial("iv_glucose");
    public static final RegistryObject<Item> IV_AMINO_ACIDS = vial("iv_amino_acids");
    public static final RegistryObject<Item> IV_LIPIDS = vial("iv_lipids");
    public static final RegistryObject<Item> IV_VITAMINS = vial("iv_vitamins");
    // Хирургия (третий этап, п. 4.4)
    public static final RegistryObject<Item> SCALPEL = tool("scalpel", () -> new SurgicalInstrumentItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> HEMOSTAT = tool("hemostat", () -> new SurgicalInstrumentItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> RETRACTOR = tool("retractor", () -> new SurgicalInstrumentItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SURGICAL_DRILL = tool("surgical_drill", () -> new SurgicalInstrumentItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> OSTEOSYNTHESIS_KIT = medical("osteosynthesis_kit", 8);
    public static final RegistryObject<Item> VASCULAR_SUTURE = medical("vascular_suture", 16);
    public static final RegistryObject<Item> CHEST_DRAIN = medical("chest_drain", 8);
    public static final RegistryObject<Item> SURGICAL_MASK = tool("surgical_mask", () -> new SurgicalMaskItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SURGICAL_GLOVES = medical("surgical_gloves", 1);
    // Ампутация и протезы (третий этап, п. 6)
    public static final RegistryObject<Item> BONE_SAW = tool("bone_saw", () -> new SurgicalInstrumentItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PROSTHETIC_FOOT = tool("prosthetic_foot", () -> new ProstheticItem(
            BodyPartState.Prosthesis.FOOT, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PEG_LEG = tool("peg_leg", () -> new ProstheticItem(
            BodyPartState.Prosthesis.PEG_LEG, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PROSTHETIC_HOOK = tool("prosthetic_hook", () -> new ProstheticItem(
            BodyPartState.Prosthesis.HOOK, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MANNEQUIN_LEG = tool("mannequin_leg", () -> new ProstheticItem(
            BodyPartState.Prosthesis.MANNEQUIN_LEG, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MANNEQUIN_ARM = tool("mannequin_arm", () -> new ProstheticItem(
            BodyPartState.Prosthesis.MANNEQUIN_ARM, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MECHANICAL_LEG = tool("mechanical_leg", () -> new ProstheticItem(
            BodyPartState.Prosthesis.MECHANICAL_LEG, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MECHANICAL_ARM = tool("mechanical_arm", () -> new ProstheticItem(
            BodyPartState.Prosthesis.MECHANICAL_ARM, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MODERN_LEG = tool("modern_leg", () -> new ProstheticItem(
            BodyPartState.Prosthesis.MODERN_LEG, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MODERN_ARM = tool("modern_arm", () -> new ProstheticItem(
            BodyPartState.Prosthesis.MODERN_ARM, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PROSTHETIC_COVER = medical("prosthetic_cover", 8);
    public static final RegistryObject<Item> PROSTHETIC_SLEEVE = medical("prosthetic_sleeve", 8);
    // Органы вне тела (п. 7)
    public static final RegistryObject<Item> ORGAN_CONTAINER = medical("organ_container", 4);
    public static final RegistryObject<Item> ORGAN = tool("organ", () -> new OrganItem(new Item.Properties().stacksTo(1)));
    /** Циклоспорин — укол шприц-ручкой (замечание 09.10, И25; был в таблетках). */
    public static final RegistryObject<Item> CYCLOSPORINE = pen("cyclosporine");
    // Диабет (п. 8)
    public static final RegistryObject<Item> INSULIN = pen("insulin");
    public static final RegistryObject<Item> GLUCOSE_TABLETS = pills("glucose_tablets");
    public static final RegistryObject<Item> GLUCOMETER = tool("glucometer", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SEVERED_LIMB = tool("severed_limb", () -> new SeveredLimbItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> LARYNGOSCOPE = tool("laryngoscope", () -> new MedicalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ENDOTRACHEAL_TUBE = medical("endotracheal_tube", 8);
    public static final RegistryObject<Item> MEDCARD = tool("medcard", () -> new MedcardItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> GM_SCANNER = tool("gm_scanner", () -> new GmScannerItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.rpmedicine"))
            .icon(() -> new ItemStack(BANDAGE.get()))
            .displayItems((params, out) -> {
                // По смыслу, в порядке оказания помощи; не попавшее в список — в конце.
                Set<String> shown = new HashSet<>();
                for (String id : ModItems.TAB_ORDER) {
                    // Органы и конечности — каждый вид отдельно (замечание 10 второй проверки).
                    if (id.equals("organ") && shown.add(id)) {
                        for (var o : Organ.VALUES) out.accept(unstarted(
                                OrganItem.create(ORGAN.get(), o, 0, null, "", 0)));
                        continue;
                    }
                    if (id.equals("severed_limb") && shown.add(id)) {
                        for (var p : new BodyPart[]{BodyPart.LEFT_UPPER_ARM, BodyPart.LEFT_FOREARM, BodyPart.LEFT_HAND,
                                BodyPart.LEFT_THIGH, BodyPart.LEFT_SHIN, BodyPart.LEFT_FOOT})
                            out.accept(unstarted(SeveredLimbItem.create(SEVERED_LIMB.get(), new Limbs.Cut(p, p.limb().get(2)), new UUID(0, 0), "", 0)));
                        continue;
                    }
                    for (RegistryObject<? extends Item> ro : ALL) {
                        if (ro.getId().getPath().equals(id) && shown.add(id)) out.accept(ro.get());
                    }
                }
                // Шприц для забора крови устарел (его заменил обычный шприц) — во вкладке не показываем.
                for (RegistryObject<? extends Item> ro : ALL)
                    if (!ro.getId().getPath().equals("blood_draw_syringe") && shown.add(ro.getId().getPath())) out.accept(ro.get());
            })
            .build());

    /** Предмет из вкладки: срок хранения пойдёт, когда возьмут в инвентарь. */
    private static ItemStack unstarted(ItemStack st) {
        if (st.getTag() != null) st.getTag().remove("Taken");
        return st;
    }

    /**
     * Порядок во вкладке: наборы, раны, дыхание, таблетки, уколы, капельницы и кровь, диагностика, хирургия, мебель
     * госпиталя, протезы и органы, документы.
     */
    private static final String[] TAB_ORDER = {
            "first_aid_kit", "medical_pouch", "stabilization_kit", "lr_ai2", "lr_cms", "lr_surv12", "lr_goldenstar",
            "bandage", "pressure_dressing", "hemostatic_gauze", "tourniquet", "esmarch", "occlusive_dressing", "antiseptic",
            "chlorhexidine_hands", "chlorhexidine_skin", "chlorhexidine_concentrate",
            "antibiotic_ointment", "lr_vaseline", "cold_pack", "warming_ointment", "suture_kit", "scissors", "splint",
            "decompression_needle", "airway", "ambu_bag", "laryngoscope", "endotracheal_tube", "defibrillator", "ammonia", "inhaler",
            "painkillers", "paracetamol", "ibuprofen", "lr_ibuprofen", "tramadol", "amoxicillin", "lr_amoxycillin", "cyclosporine", "haloperidol", "nitrazepam",
            "glucose_tablets", "cyanide_capsule",
            "morphine", "adrenaline", "txa", "ketorolac", "naloxone", "ceftriaxone", "diazepam", "atropine", "lidocaine", "ketamine",
            "propofol", "insulin", "regenerine",
            "stim_propitol", "stim_st1", "stim_st6", "stim_sgustin", "stim_agf1", "stim_perftoran", "stim_l1", "stim_meldonium",
            "stim_trimafen", "stim_3b", "stim_2a2", "stim_mule", "stim_p22", "stim_p16", "stim_regenerat", "stim_st9", "stim_st12",
            "stim_obdolbos", "syringe", "filled_syringe", "dirty_syringe", "used_pen",
            "iv_catheter", "saline", "used_iv_bag", "norepinephrine", "iv_glucose", "iv_amino_acids", "iv_lipids", "iv_vitamins",
            "empty_blood_bag", "blood_bag", "test_tube", "blood_sample", "blood_type_test", "dirty_test_tube", "lancet", "lab_report",
            "pulse_oximeter", "tonometer", "stethoscope", "thermometer", "glucometer", "hemoanalyzer", "portable_scanner",
            "surgical_mask", "surgical_gloves", "scalpel", "hemostat", "retractor", "surgical_tweezers", "vascular_suture",
            "surgical_drill", "osteosynthesis_kit", "chest_drain", "bone_saw",
            "hospital_bed", "operating_table", "iv_stand", "vitals_monitor", "medicine_cabinet", "medicine_crate", "sterilizer",
            "lab_table", "thermostat", "oxygen_tank",
            "prosthetic_foot", "peg_leg", "prosthetic_hook",
            "mannequin_leg", "mannequin_arm", "mechanical_leg", "mechanical_arm", "modern_leg", "modern_arm", "prosthetic_cover", "prosthetic_sleeve",
            "organ_container", "organ", "severed_limb", "body_bag",
            "medcard", "gm_scanner"};

    /** Шприц-ручка (решение 06.10): объём и мл на дозу — {@link Dosing}; пустая становится использованной. */
    private static RegistryObject<Item> pen(String name) {
        // Прочность — десятые доли мл (шаг укола 0,1 мл).
        return tool(name, () -> new MedicalItem(new Item.Properties().durability(Dosing.spec(name).volumeMl() * 10)));
    }

    /** Флакон препарата: набирается многоразовым шприцем; объём — {@link Dosing}. */
    private static RegistryObject<Item> vial(String name) {
        return tool(name, () -> new MedicalItem(new Item.Properties().durability(Dosing.spec(name).volumeMl() * 10)));
    }

    /** Банка таблеток: 16 штук, тратится по одной (замечание 10.10, Ф17). */
    private static RegistryObject<Item> pills(String name) {
        return tool(name, () -> new MedicalItem(new Item.Properties().durability(16)));
    }

    private static RegistryObject<Item> medical(String name, int stack) {
        return tool(name, () -> new MedicalItem(new Item.Properties().stacksTo(stack)));
    }

    private static RegistryObject<Item> tool(String name, Supplier<Item> sup) {
        RegistryObject<Item> ro = ITEMS.register(name, sup);
        ALL.add(ro);
        return ro;
    }

    private ModItems() {}
}
