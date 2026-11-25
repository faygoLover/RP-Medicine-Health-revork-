package faygolover.rpmedicine.gametest;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.capability.MedicalCapability;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.capability.MedicalNbt;
import faygolover.rpmedicine.core.BloodType;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.TreeSet;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.core.StepInput;

/**
 * Края состояния тела: каждое поле в сохранении, смерть, возврат из Края, перезаход. Страховка перед переводом данных
 * на общий механизм RP Core (план {@code _family/refactor}, задача T0.3): тесты обязаны проходить и до, и после.
 */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class MedicalEdgeTests {
    private MedicalEdgeTests() {}

    static final String T = MedicalGameTests.T;
    /** Ветка в ForgeCaps игрока. Менять нельзя: так лежит в сохранениях живого сервера. */
    static final String KEY = "rpmedicine:medical";

    /**
     * Поля {@code MedicalState}, которые сейчас в NBT не пишутся. Список — снимок на 15.11.2026, разбор в
     * docs/test_findings.md (часть полей временные по замыслу). Новое поле, забытое в {@code MedicalNbt}, уронит тест; поле из списка, которое начали
     * сохранять, тоже — тогда убрать его отсюда.
     */
    static final Set<String> NOT_SAVED = Set.of(
            "acutePain", "acutePainSeconds", "ambuSeconds", "asthmaAttackSeconds", "asthmaLoad", "cprAccum",
            "cprRecentSeconds", "cprSeconds", "deafSeconds", "dizzySeconds", "exposureLast", "exposureRule",
            "exposureStart", "faintSeconds", "headacheSeconds", "hypoxiaSeconds", "inhalerSeconds",
            "lowPressureSeconds", "luckCooldown", "nauseaSeconds", "nutrients[0]", "nutrients[last]",
            "nutritionKnown", "onOxygen", "panicSeconds", "pendingStamina", "poorAppetite", "profileBloodMl",
            "resistant", "satiety", "spinVomitCooldown", "spinVomitIn", "stressHeartRate", "substanceTraits",
            "thirst", "timePaused", "vomitTimer",
            // Вес 2.0: состояние тела и сухую массу каждый шаг даёт мод питания.
            "bodyState", "leanIndex",
            // Реанимация в одиночку (docs/17, раздел 9): временные по замыслу.
            "ventChargeSeconds", "cprQuality", "resusLevel",
            // Прострел боли (docs/19_pain.md).
            "flinchSeconds");

    /**
     * Поля, которые пишутся только вместе с другим полем (время жгута — при наложенном жгуте, срастание — при
     * переломе, протез — при отсутствующей конечности и т. п.). Изменением одного поля их не проверить; в
     * {@code MedicalNbt} они есть. Проверка их парами — отдельная задача.
     */
    static final Set<String> SAVED_WITH_OTHER = Set.of(
            "bloodDripRate", "bloodDripSpoiled", "bloodDripType", "neckTourniquetSeconds", "seizureSeconds",
            "sinceDose[0]", "sinceDose[last]", "strength", "parts[0].foreignBodySeconds", "parts[0].fractureHeal",
            "parts[0].muscleSeconds", "parts[0].prosthesis", "parts[0].skullClosed", "parts[0].splintQuality",
            "parts[0].surgeryCheckSeconds", "parts[0].surgeryContamination", "parts[0].surgeryOpenSeconds",
            "parts[0].tourniquetSeconds", "parts[last].foreignBodySeconds", "parts[last].fractureHeal",
            "parts[last].muscleSeconds", "parts[last].prosthesis", "parts[last].skullClosed",
            "parts[last].splintQuality", "parts[last].surgeryCheckSeconds", "parts[last].surgeryContamination",
            "parts[last].surgeryOpenSeconds", "parts[last].tourniquetSeconds");

    /** Поля, которые пишутся, но после чтения и повторной записи дают другой тег (чтение их правит). */
    static final Set<String> NOT_RESTORED = Set.of();

    /** Каждое простое поле состояния тела попадает в NBT и читается обратно. */
    @GameTest(template = T, batch = "medical_edge_nbt")
    public static void nbtCoversEveryField(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        NbtCoverage.Result r = NbtCoverage.check(() -> new MedicalState(s), MedicalNbt::write,
                (m, t) -> MedicalNbt.read(m, t, s), "faygolover.rpmedicine");
        Set<String> newLost = new TreeSet<>(r.notSaved);
        newLost.removeAll(NOT_SAVED);
        newLost.removeAll(SAVED_WITH_OTHER);
        Set<String> nowSaved = new TreeSet<>(NOT_SAVED);
        nowSaved.removeAll(r.notSaved);
        Set<String> newBroken = new TreeSet<>(r.notRestored);
        newBroken.removeAll(NOT_RESTORED);
        Set<String> nowRestored = new TreeSet<>(NOT_RESTORED);
        nowRestored.removeAll(r.notRestored);
        StringBuilder sb = new StringBuilder();
        if (!newLost.isEmpty()) sb.append(" НЕ СОХРАНЯЮТСЯ: ").append(newLost);
        if (!newBroken.isEmpty()) sb.append(" ЧИТАЮТСЯ НЕ ТАК: ").append(newBroken);
        if (!nowSaved.isEmpty()) sb.append(" теперь сохраняются, убрать из NOT_SAVED: ").append(nowSaved);
        if (!nowRestored.isEmpty()) sb.append(" теперь читаются, убрать из NOT_RESTORED: ").append(nowRestored);
        if (!r.errors.isEmpty()) sb.append(" ОШИБКИ: ").append(r.errors);
        if (sb.length() > 0) h.fail("Проверено полей " + r.checked + "." + sb + " Не проверялись (коллекции): " + r.skipped);
        h.succeed();
    }

    /** Болезни (docs/18, этап 1): запись с временем до начала и тяжестью переживает запись и чтение; неизвестный id отбрасывается. */
    @GameTest(template = T, batch = "medical_edge_diseases")
    public static void diseasesRoundTrip(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = new MedicalState(s);
        var c = new faygolover.rpmedicine.core.Diseases.Case("flu", 30, 65);
        c.elapsedSeconds = 12;
        c.target = 70;
        c.rampSeconds = 5;
        m.diseases.put("flu", c);
        CompoundTag t = MedicalNbt.write(m);
        net.minecraft.nbt.ListTag l = t.getList("diseases", net.minecraft.nbt.Tag.TAG_COMPOUND);
        CompoundTag ghost = new CompoundTag();
        ghost.putString("id", "no_such_disease");
        ghost.putFloat("level", 50);
        l.add(ghost);
        MedicalState back = new MedicalState(s);
        MedicalNbt.read(back, t, s);
        var r = back.diseases.get("flu");
        if (back.diseases.size() != 1 || r == null) h.fail("Болезни после чтения: " + back.diseases.keySet());
        else if (r.delaySeconds != 30 || r.level != 65 || r.elapsedSeconds != 12 || r.target != 70 || r.rampSeconds != 5) h.fail("Поля записи болезни не совпали");
        else if (!MedicalNbt.write(new MedicalState(s)).equals(MedicalNbt.write(fresh(s)))) h.fail("Здоровый тег изменился");
        h.succeed();
    }

    private static MedicalState fresh(MedicalSettings s) {
        return new MedicalState(s);
    }

    /** Старое сохранение без данных мода: читается без ошибок и даёт то же, что новый игрок. */
    @GameTest(template = T, batch = "medical_edge_empty")
    public static void nbtEmptyLoad(GameTestHelper h) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = new MedicalState(s);
        MedicalNbt.read(m, new CompoundTag(), s);
        CompoundTag fresh = MedicalNbt.write(new MedicalState(s));
        CompoundTag loaded = MedicalNbt.write(m);
        if (!fresh.equals(loaded)) h.fail("После чтения пустого тега состояние отличается от нового игрока");
        h.succeed();
    }

    static void mark(MedicalState m) {
        m.weightKg = 91.5;
        m.heightCm = 187;
        m.bloodType = BloodType.AB_NEG;
        m.parts[0].trauma = 12.5;
        m.parts[1].scars = 2;
        m.parts[2].fracturesHealed = 1;
        m.parts[3].dislocations = 3;
    }

    /** Смерть: вес, рост, группа крови, следы травм и шрамы остаются при любых настройках keep_after_death. */
    @GameTest(template = T, batch = "medical_edge_death")
    public static void deathKeepsBodyAndScars(GameTestHelper h) {
        ServerPlayer p = MedicalGameTests.player(h, 2.5, 2.5);
        MedicalData d = MedicalCapability.get(p);
        if (d == null) { h.fail("Нет медицинских данных у игрока"); return; }
        mark(d.state);
        d.leaveBody = false;
        d.noMinigames = true;
        ServerPlayer n = h.getLevel().getServer().getPlayerList().respawn(p, false);
        try {
            MedicalData nd = MedicalCapability.get(n);
            if (nd == null) { h.fail("Нет медицинских данных после возрождения"); return; }
            MedicalState m = nd.state;
            if (m.weightKg != 91.5 || m.heightCm != 187) h.fail("Вес или рост после смерти: " + m.weightKg + ", " + m.heightCm);
            if (m.bloodType != BloodType.AB_NEG) h.fail("Группа крови после смерти: " + m.bloodType);
            if (m.parts[0].trauma != 12.5 || m.parts[1].scars != 2 || m.parts[2].fracturesHealed != 1 || m.parts[3].dislocations != 3)
                h.fail("Следы травм или шрамы после смерти потеряны");
            if (nd.leaveBody || !nd.noMinigames) h.fail("Личные настройки (тело при выходе, без мини-игр) после смерти потеряны");
        } finally {
            MedicalGameTests.remove(h, n);
        }
        h.succeed();
    }

    /** Возврат из Края (не смерть): состояние тела то же целиком. */
    @GameTest(template = T, batch = "medical_edge_end")
    public static void endReturnKeepsAll(GameTestHelper h) {
        ServerPlayer p = MedicalGameTests.player(h, 2.5, 2.5);
        MedicalData d = MedicalCapability.get(p);
        if (d == null) { h.fail("Нет медицинских данных у игрока"); return; }
        mark(d.state);
        CompoundTag before = MedicalNbt.write(d.state);
        ServerPlayer n = h.getLevel().getServer().getPlayerList().respawn(p, true);
        try {
            MedicalData nd = MedicalCapability.get(n);
            if (nd == null || !before.equals(MedicalNbt.write(nd.state))) h.fail("После возврата из Края состояние тела изменилось");
        } finally {
            MedicalGameTests.remove(h, n);
        }
        h.succeed();
    }

    /** Перезаход: данные игрока записаны и прочитаны, ветка мода в сохранении та же. */
    @GameTest(template = T, batch = "medical_edge_relog")
    public static void relogKeeps(GameTestHelper h) {
        ServerPlayer p = MedicalGameTests.player(h, 2.5, 2.5);
        ServerPlayer q = MedicalGameTests.player(h, 3.5, 2.5);
        try {
            MedicalData d = MedicalCapability.get(p);
            if (d == null) { h.fail("Нет медицинских данных у игрока"); return; }
            mark(d.state);
            CompoundTag saved = p.saveWithoutId(new CompoundTag());
            if (!saved.getCompound("ForgeCaps").contains(KEY)) h.fail("В сохранении игрока нет ветки ForgeCaps." + KEY);
            q.load(saved);
            MedicalData qd = MedicalCapability.get(q);
            if (qd == null || !d.save().equals(qd.save())) h.fail("После перезахода медицинские данные изменились");
        } finally {
            MedicalGameTests.remove(h, p, q);
        }
        h.succeed();
    }

    /**
     * Эталон времени тела в ядре ({@code StepInput.REFERENCE_RP_SCALE}) равен общему эталону RP Core. Ядро не зависит
     * от RP Core и держит своё число; этот тест не даёт им разойтись.
     */
    @GameTest(template = T, batch = "med_edge_reference")
    public static void bodyReferenceMatchesCore(GameTestHelper h) {
        if (StepInput.REFERENCE_RP_SCALE != RpCoreAPI.BODY_REFERENCE)
            h.fail("Эталон времени тела в Medicine и в RP Core разошёлся");
        h.succeed();
    }
}
