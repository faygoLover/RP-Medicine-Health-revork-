package faygolover.rpmedicine.integration;

import faygolover.rpcore.api.BodyProvider;
import faygolover.rpcore.api.RpIds;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Wound;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.server.ExamService;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.Set;

/**
 * RP Medicine — мод тела для RP Core. Перки RP Perks при Medicine не выключаются, а работают через неё:
 * здоровье «Живучего» — черта, «Бешенство ботаника» — от общего состояния, «Неудачливый» подворачивает
 * голеностоп настоящим вывихом, кофеиновая ломка — физиология веществ.
 */
public final class CoreBody implements BodyProvider {
    private static final Set<ResourceLocation> HANDLES = Set.of(RpIds.BODY_HEALTH, RpIds.BODY_CAFFEINE, RpIds.BODY_SPRAIN, RpIds.BODY_NUTRITION,
            RpIds.BODY_BRUISES, RpIds.BODY_MUSCLES, RpIds.BODY_SENSATIONS, RpIds.BODY_CONDITIONS);

    /** Ощущения других модов (ключ перевода → до какого времени, мс) — в ряду своих жалоб над панелью. */
    private static final java.util.Map<java.util.UUID, java.util.Map<String, Long>> SENSATIONS = new java.util.HashMap<>();

    @Override
    public boolean handles(ResourceLocation feature) {
        return HANDLES.contains(feature);
    }

    @Override
    public float condition(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null) return 1f;
        return (float) Math.max(0, Math.min(1, ExamService.overall(m, MedicalSettings.get()) / 100.0));
    }

    /** Без сознания — нокдаун (RP PDA: не говорит, КПК не открывается, пишет только админу). */
    @Override
    public boolean unconscious(Player player) {
        MedicalState m = Medical.state(player);
        return m != null && m.isDown();
    }

    /** Неудачное падение: вывих голеностопа (вправляет медик) с ушибом и острой болью. */
    @Override
    public boolean sprain(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null) return false;
        BodyPart foot = player.getRandom().nextBoolean() ? BodyPart.RIGHT_FOOT : BodyPart.LEFT_FOOT;
        BodyPartState ps = m.part(foot);
        if (ps.missing || ps.prosthesis != BodyPartState.Prosthesis.NONE) {
            foot = foot == BodyPart.RIGHT_FOOT ? BodyPart.LEFT_FOOT : BodyPart.RIGHT_FOOT;
            ps = m.part(foot);
            if (ps.missing || ps.prosthesis != BodyPartState.Prosthesis.NONE) return false;
        }
        if (!ps.hasFracture()) ps.dislocated = true;
        ps.wounds.add(new Wound(WoundType.BRUISE, 10));
        m.painSpike(35, 30);
        Medical.changed(player);
        return true;
    }

    /** Голодный обморок или от жажды (RP Culinary): человек падает без сознания и сам очнётся. */
    @Override
    public boolean faint(Player player, int seconds) {
        MedicalState m = Medical.state(player);
        if (m == null) return false;
        m.faintSeconds = Math.max(m.faintSeconds, seconds);
        Medical.changed(player);
        return true;
    }

    // ------------------------------------------------------------------ розетки Core 0.5 (0.7.0)

    /** Часть тела RP Core ({@code rpcore:part/left_arm}) → наша; null — не знаем такую. */
    static BodyPart part(ResourceLocation id) {
        String path = id.getPath();
        if (path.startsWith("part/")) path = path.substring(5);
        return BodyPart.byId(path).orElse(null);
    }

    /** Ушиб (тренировки: уронил гантель, сорвался с турника): рана-ушиб по силе, короткая боль. Хрупкий — сильнее, Крепкий — слабее. */
    @Override
    public boolean bruise(Player player, ResourceLocation partId, double severity) {
        MedicalState m = Medical.state(player);
        BodyPart part = part(partId);
        if (m == null || part == null) return false;
        BodyPartState ps = m.part(part);
        if (ps.missing) return true;
        MedicalSettings s = MedicalSettings.get();
        double k = 1.0;
        if (faygolover.rpcore.api.RpCoreAPI.hasTrait(player, RpIds.FRAGILE)) k *= 1.2;
        if (faygolover.rpcore.api.RpCoreAPI.hasTrait(player, RpIds.TOUGH)) k *= 0.8;
        double sev = (s.bruiseMinSeverity + (s.bruiseMaxSeverity - s.bruiseMinSeverity) * Math.max(0, Math.min(1, severity))) * k;
        ps.wounds.add(new Wound(WoundType.BRUISE, sev));
        m.painSpike(Math.min(60, sev * 1.2), 6);
        Medical.changed(player);
        return true;
    }

    /** Перегрузка мышц: 1 — боль в мышцах, 2 — растяжение, 3 — надрыв (заживают по времени, см. {@code Body.strain}). */
    @Override
    public boolean strain(Player player, ResourceLocation partId, int stage) {
        MedicalState m = Medical.state(player);
        BodyPart part = part(partId);
        if (m == null || part == null) return false;
        MedicalSettings s = MedicalSettings.get();
        if (!faygolover.rpmedicine.core.Body.strain(m.part(part), stage, s)) return false;
        if (stage >= 2) m.painSpike(stage >= 3 ? 55 : 35, stage >= 3 ? 20 : 10);
        Medical.changed(player);
        return true;
    }

    /** Нагружать нельзя: нет части, перелом, вывих, надрыв, сильная боль в ней. */
    @Override
    public boolean canExert(Player player, ResourceLocation partId) {
        MedicalState m = Medical.state(player);
        BodyPart part = part(partId);
        if (m == null || part == null) return true;
        if (m.isDown()) return false;
        BodyPartState ps = m.part(part);
        if (ps.missing || ps.hasFracture() || ps.dislocated || ps.muscle >= 3) return false;
        MedicalSettings s = MedicalSettings.get();
        return faygolover.rpmedicine.core.Physiology.partPain(m, ps, s) < s.exertPainLimit;
    }

    /** Боль режет опыт: ощущаемая боль (обезболивание её снимает) от «с этой боли» до «минимум». */
    @Override
    public double learningFactor(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null) return 1.0;
        if (m.isDown()) return 0.0;
        MedicalSettings s = MedicalSettings.get();
        double t = (m.pain - s.learningPainFrom) / Math.max(1, s.learningPainTo - s.learningPainFrom);
        t = Math.max(0, Math.min(1, t));
        return 1.0 - t * (1.0 - s.learningMin);
    }

    /** Последствие питания от RP Culinary: храним тяжесть, физиология и осмотр — у нас ({@code NutritionConditions}). */
    @Override
    public boolean condition(Player player, ResourceLocation id, double severity) {
        MedicalState m = Medical.state(player);
        if (m == null) return false;
        int i = id.equals(RpIds.COND_OVERFILL) ? faygolover.rpmedicine.core.NutritionConditions.OVERFILL
                : id.equals(RpIds.COND_STOMACH_INJURY) ? faygolover.rpmedicine.core.NutritionConditions.STOMACH
                : id.equals(RpIds.COND_OVERHYDRATION) ? faygolover.rpmedicine.core.NutritionConditions.OVERHYDRATION
                : id.equals(RpIds.COND_SCURVY) ? faygolover.rpmedicine.core.NutritionConditions.SCURVY
                : id.equals(RpIds.COND_KIDNEY_STONES) ? faygolover.rpmedicine.core.NutritionConditions.KIDNEY
                : id.equals(RpIds.COND_PROTEIN_DEFICIENCY) ? faygolover.rpmedicine.core.NutritionConditions.PROTEIN
                : id.equals(RpIds.COND_HIGH_PRESSURE) ? faygolover.rpmedicine.core.NutritionConditions.PRESSURE : -1;
        if (i < 0) return false;
        faygolover.rpmedicine.core.NutritionConditions.set(m, i, severity, MedicalSettings.get());
        Medical.changed(player);
        return true;
    }

    /** Ощущение от другого мода — показать так же, как свои жалобы (в их ряду над панелью). */
    @Override
    public double sleepAid(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null) return 0;
        double sum = 0;
        // Снотворное действует сразу после приёма: считаем и то, что ещё всасывается.
        for (var l : m.drugLevels.values()) {
            if (l.drug == null) continue;
            boolean hypnotic = false;
            for (var d : l.drug.effects()) if (d.effect() == faygolover.rpmedicine.core.DrugEffect.HYPNOTIC) hypnotic = true;
            double level = l.plasma + l.depot;
            if (hypnotic && level >= l.drug.kinetics().minLevel()) sum += level;
        }
        return sum;
    }

    /** Руки: не лежит, не зафиксирован, не связан, хотя бы одна работает. */
    @Override
    public boolean handsFree(Player player) {
        var d = Medical.data(player);
        if (d != null && d.lastMods != null && d.lastMods.armsDisabled) return false;
        return !Integrations.cuffed(player);
    }

    @Override
    public double intoxication(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : m.intoxication;
    }

    /**
     * Насколько сущность лежит: игрок — по своему состоянию; тело вышедшего игрока лежит всегда (без состояния —
     * как мёртвое, с состоянием — не выше «на ногах» → нокдаун).
     */
    @Override
    public DownState down(net.minecraft.world.entity.Entity entity) {
        if (entity instanceof faygolover.rpmedicine.entity.BodyStubEntity stub) {
            MedicalState m = stub.state();
            if (m == null) return DownState.CLINICAL;
            return m.down == MedicalState.Down.NONE ? DownState.KNOCKDOWN : DOWN[m.down.ordinal()];
        }
        MedicalState m = Medical.state(entity);
        return m == null ? DownState.NONE : DOWN[m.down.ordinal()];
    }

    private static final DownState[] DOWN = DownState.values();

    @Override
    public boolean withdrawal(Player player) {
        MedicalState m = Medical.state(player);
        return m != null && faygolover.rpmedicine.core.Substances.anyWithdrawal(m, MedicalSettings.get());
    }

    /** Зависим, ломки нет, но тянет: за полсуток до ломки или после острой фазы. На паузе времени — нет. */
    @Override
    public boolean craving(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null || m.timePaused) return false;
        MedicalSettings ms = MedicalSettings.get();
        for (faygolover.rpmedicine.core.Substance x : faygolover.rpmedicine.core.Substance.VALUES) {
            if (faygolover.rpmedicine.core.Substances.dependent(m, x) && !faygolover.rpmedicine.core.Substances.withdrawal(m, x, ms)
                    && (faygolover.rpmedicine.core.Substances.craving(m, x, ms)
                    || m.sinceDose[x.ordinal()] >= faygolover.rpmedicine.core.Substances.onsetSeconds(x, ms) / 2)) return true;
        }
        return false;
    }

    @Override
    public String formerAddiction(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null || m.timePaused) return null;
        for (faygolover.rpmedicine.core.Substance x : faygolover.rpmedicine.core.Substance.VALUES)
            if (faygolover.rpmedicine.core.Substances.formerAddict(m, x)) return x.id;
        return null;
    }

    @Override
    public double antipsychotic(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : m.effect(faygolover.rpmedicine.core.DrugEffect.ANTIPSYCHOTIC);
    }

    /** Заражение крови от еды (RP Culinary): сепсис не ниже заданного и его рост ещё {@code hours} часов. */
    @Override
    public boolean infect(Player player, double sepsis, double hours) {
        MedicalState m = Medical.state(player);
        if (m == null) return false;
        m.sepsis = Math.min(100, Math.max(m.sepsis, sepsis));
        m.spoiledBloodSeconds = Math.max(m.spoiledBloodSeconds, hours * 3600);
        return true;
    }

    @Override
    public boolean stimulated(Player player) {
        MedicalState m = Medical.state(player);
        return m != null && m.stimulantSeconds > 0;
    }

    @Override
    public double temperatureOffset(Player player) {
        return Integrations.lso() && player instanceof net.minecraft.server.level.ServerPlayer sp
                ? faygolover.rpmedicine.integration.lso.LsoCompat.temperatureOffset(sp) : 0;
    }

    @Override
    public java.util.UUID bodyOwner(net.minecraft.world.entity.Entity entity) {
        return entity instanceof faygolover.rpmedicine.entity.BodyStubEntity stub ? stub.ownerId() : null;
    }

    @Override
    public boolean inHospitalBed(Player player) {
        return faygolover.rpmedicine.hospital.BedPose.onBed(player);
    }

    @Override
    public double pain(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : m.pain;
    }

    @Override
    public double sedation(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : m.effect(faygolover.rpmedicine.core.DrugEffect.SEDATION);
    }

    @Override
    public boolean sensation(Player player, String key) {
        if (key == null || key.isEmpty()) return false;
        long until = System.currentTimeMillis() + (long) (MedicalSettings.get().externalSensationSeconds * 1000);
        SENSATIONS.computeIfAbsent(player.getUUID(), k -> new java.util.LinkedHashMap<>()).put(key, until);
        Medical.changed(player);
        return true;
    }

    /** Действующие ощущения других модов (просроченные убираются). */
    public static java.util.List<String> sensations(Player player) {
        var map = SENSATIONS.get(player.getUUID());
        if (map == null) return java.util.List.of();
        long now = System.currentTimeMillis();
        map.values().removeIf(t -> t < now);
        if (map.isEmpty()) {
            SENSATIONS.remove(player.getUUID());
            return java.util.List.of();
        }
        return new java.util.ArrayList<>(map.keySet());
    }

    public static void forget(Player player) {
        SENSATIONS.remove(player.getUUID());
    }

    /** Вес и жир, которые Medicine хранила до мода питания: он берёт их при первом знакомстве с игроком. */
    @Override
    public double weightKg(Player player) {
        MedicalState m = Medical.state(player);
        return m != null ? m.weightKg : Double.NaN;
    }

    @Override
    public double bodyFatPercent(Player player) {
        MedicalState m = Medical.state(player);
        return m != null ? m.bodyFat : Double.NaN;
    }
}
