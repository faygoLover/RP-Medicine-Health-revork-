package faygolover.rpmedicine.capability;

import faygolover.rpmedicine.core.GameplayEffects;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;

/**
 * Медицинские данные игрока на сервере: сохраняемое состояние плюс служебные поля, которые не
 * пишутся на диск (накопители движения за шаг, что уже отправлено клиенту).
 */
public final class MedicalData {
    public final MedicalState state = new MedicalState();

    // --- накопители между шагами физиологии (не сохраняются) ---
    /** Свой счётчик тиков для шага физиологии (не зависит от tickCount, который трогают другие моды). */
    public int ticks;
    /** Что в прошлый раз взяли у мода питания (RP Culinary): если Medicine сама поменяла вес, жир или воду
     *  (команда, медкарта, рвота, высокий сахар) — передать ему разницу. NaN — ещё не брали. */
    public double nutritionWeight = Double.NaN;
    public double nutritionFat = Double.NaN;
    public double nutritionThirst = Double.NaN;
    public double sprintTicks;
    /** Когда последний раз напомнили «Ампутанту» выбрать конечность (тик сервера). */
    public long amputeePromptTick;
    /** Сколько раз за эту сессию напомнили (не сохраняется): после amputeeAutoMinutes выбор делается сам. */
    public int amputeeReminders;
    public int jumps;
    public double distance;
    /** Капли крови на полу (BloodStains): доли капли. Не сохраняется. */
    public double stainAcc;
    public double lastX = Double.NaN;
    public double lastZ;

    // --- синхронизация ---
    /** Хеш последнего отправленного клиенту собственного состояния. */
    public int lastSelfHash;
    /** Последний применённый набор модификаторов (чтобы не трогать атрибуты каждый шаг). */
    public int lastModsHash;
    /** Тик, когда в последний раз звали администратора. */
    public long lastAdminCall = Long.MIN_VALUE / 2;
    /** Состояние изменилось: пересчитать последствия и синхронизировать. */
    public boolean dirty = true;
    /** Последнее отправленное клиенту собственное состояние. */
    public Object lastSelf;
    /** Последние посчитанные последствия травм (для проверок в событиях). */
    public GameplayEffects.Mods lastMods = new GameplayEffects.Mods();
    /** Несёт тело (замедление, без бега и стрельбы). */
    public boolean carrying;
    /** Кто из игроков ударил последним и в каком тике сервера: для психики ударившего. Не сохраняется. */
    @Nullable
    public UUID lastHitBy;
    public int lastHitTick;
    /** Сила того, кто тащит (множитель от RP Perks; 1 — средняя): меньше замедление при переноске. */
    public double carryStrength = 1.0;
    /** Тащит «пациентом вперёд» — идёт на тело и толкает его перед собой (ещё медленнее, замечание 24). */
    public boolean carryPushing;
    /** Идёт лечение с прогресс-баром (замедление). */
    public boolean treating;
    /** Окно счётчика правок медкарты (не сохраняется). */
    public int medcardWindowTick = Integer.MIN_VALUE / 2;
    public int medcardWindowCount;

    // --- госпиталь ---
    /** Койка, на которой лежит игрок (null — не на койке). Сохраняется. */
    @Nullable
    public BlockPos bedPos;
    /** Куда смотрит тело на койке: четверть оборота 0–3 (юг, запад, север, восток). */
    public byte bedQuarter;
    /** Кэш поиска блоков рядом (п. 14 ТЗ второго этапа: раз в 2 с, не каждый тик). */
    @Nullable
    public BlockPos monitorPos;
    public boolean nearIvStand;
    /** Койка рядом с источником кислорода. */
    public boolean nearOxygen;
    /** Лежит на операционном столе (третий этап). */
    public boolean onTable;
    public long hospitalScanTick = Long.MIN_VALUE / 2;
    public long lastAlarmTick = Long.MIN_VALUE / 2;
    /**
     * Последний модификатор температуры LSO от лихорадки. Модификатор LSO постоянный (сохраняется с
     * игроком), поэтому после входа значение неизвестно (NaN) — первый шаг его перезаписывает.
     */
    public double lastLsoFever = Double.NaN;
    /** Когда последний раз получил урон (правило «в бою — прогресс-бар»). */
    public long lastHurtTick = Long.MIN_VALUE / 2;

    /** Уровень «Медицины», заданный командой ГМа (−1 — не задан), пока в RP Perks нет атрибута. Сохраняется. */
    public int skillOverride = -1;
    /** Личная настройка игрока: оставлять тело-заглушку при выходе (приходит с клиента, не сохраняется). */
    public boolean leaveBody = true;
    /** Личная настройка «без мини-игр»: всегда прогресс-бар. */
    public boolean noMinigames;
    /** Ползёт (последнее, что сообщили окружающим). */
    public boolean crawling;
    /** Серверный разворот тела лежачего игрока (назначается при падении, рассылается клиентам). NaN — не задан. */
    public float lyingYaw = Float.NaN;
    /** Последняя разосланная маска невидимых конечностей (−1 — ещё не рассылали). */
    public int sentLimbMask = -1;
    public int sentSleeves;

    public CompoundTag save() {
        CompoundTag t = MedicalNbt.write(state);
        if (bedPos != null) t.putLong("bed", bedPos.asLong());
        if (skillOverride >= 0) t.putByte("skill", (byte) skillOverride);
        return t;
    }

    public void load(CompoundTag tag) {
        MedicalNbt.read(state, tag, MedicalSettings.get());
        bedPos = tag.contains("bed") ? BlockPos.of(tag.getLong("bed")) : null;
        skillOverride = tag.contains("skill") ? tag.getByte("skill") : -1;
        dirty = true;
    }

    public void markDirty() {
        dirty = true;
    }
}
