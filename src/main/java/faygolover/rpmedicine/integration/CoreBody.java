package faygolover.rpmedicine.integration;

import faygolover.rpmedicine.core.Limbs;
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
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.core.Body;
import faygolover.rpmedicine.core.DrugEffect;
import faygolover.rpmedicine.core.NutritionConditions;
import faygolover.rpmedicine.core.Physiology;
import faygolover.rpmedicine.core.Substance;
import faygolover.rpmedicine.core.Substances;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.hospital.BedPose;
import faygolover.rpmedicine.integration.lso.LsoCompat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * RP Medicine — мод тела для RP Core. Перки RP Perks при Medicine не выключаются, а работают через неё:
 * здоровье «Живучего» — черта, «Бешенство ботаника» — от общего состояния, «Неудачливый» подворачивает
 * голеностоп настоящим вывихом, кофеиновая ломка — физиология веществ.
 */
public final class CoreBody implements BodyProvider {
    private static final Set<ResourceLocation> HANDLES = Set.of(RpIds.BODY_HEALTH, RpIds.BODY_CAFFEINE, RpIds.BODY_SPRAIN, RpIds.BODY_NUTRITION,
            RpIds.BODY_BRUISES, RpIds.BODY_MUSCLES, RpIds.BODY_SENSATIONS, RpIds.BODY_CONDITIONS);

    /** Ощущения других модов (ключ перевода → до какого времени, мс) — в ряду своих жалоб над панелью. */
    private static final Map<UUID, Map<String, Long>> SENSATIONS = new HashMap<>();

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
        // «Рука» и «нога» RP Core — вся конечность: ушиб в случайную её часть. Точная часть («left_hand») — в неё.
        if (!partId.getPath().endsWith(part.id)) part = Limbs.pick(part.zone, new java.util.Random(player.getRandom().nextLong()));
        BodyPartState ps = m.part(part);
        if (ps.missing) return true;
        MedicalSettings s = MedicalSettings.get();
        double k = 1.0;
        if (RpCoreAPI.hasTrait(player, RpIds.FRAGILE)) k *= 1.2;
        if (RpCoreAPI.hasTrait(player, RpIds.TOUGH)) k *= 0.8;
        double sev = (s.bruiseMinSeverity + (s.bruiseMaxSeverity - s.bruiseMinSeverity) * Math.max(0, Math.min(1, severity))) * k;
        ps.wounds.add(new Wound(WoundType.BRUISE, sev));
        m.painSpike(Math.min(60, sev * 1.2), 6);
        Medical.changed(player);
        return true;
    }

    /**
     * Вспышка боли без раны (фантомные руки RP Paranormal): только боль, спадает за {@code seconds}. Core 0.17.4.
     * Сильная (ощущаемая, за вычетом обезболивания и адреналина, от порога прострелов) — сразу прострел со вскриком,
     * как обычный: на миг не побежать, прицел дёргает. 0.17.2.
     */
    @Override
    public boolean painSpike(Player player, double pain, double seconds) {
        MedicalState m = Medical.state(player);
        if (m == null) return false;
        double p = Math.max(0, Math.min(100, pain));
        m.painSpike(p, Math.max(1, seconds));
        MedicalSettings s = MedicalSettings.get();
        boolean flinch = player instanceof net.minecraft.server.level.ServerPlayer
                && faygolover.rpmedicine.core.PainEffects.feltSpike(m, p, s) >= s.painFlinchFrom;
        if (flinch) m.flinchSeconds = Math.max(m.flinchSeconds, s.painFlinchSeconds);
        Medical.changed(player);
        if (flinch) faygolover.rpmedicine.server.PainService.flinchNow((net.minecraft.server.level.ServerPlayer) player);
        return true;
    }

    /** Перегрузка мышц: 1 — боль в мышцах, 2 — растяжение, 3 — надрыв (заживают по времени, см. {@code Body.strain}). */
    @Override
    public boolean strain(Player player, ResourceLocation partId, int stage) {
        MedicalState m = Medical.state(player);
        BodyPart part = part(partId);
        if (m == null || part == null) return false;
        MedicalSettings s = MedicalSettings.get();
        if (!Body.strain(m.part(part), stage, s)) return false;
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
        MedicalSettings s = MedicalSettings.get();
        for (BodyPart p : part.zone.parts()) {
            BodyPartState ps = m.part(p);
            if (ps.missing || ps.hasFracture() || ps.dislocated || ps.muscle >= 3 || Physiology.partPain(m, ps, s) >= s.exertPainLimit) return false;
        }
        return true;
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
        int i = id.equals(RpIds.COND_OVERFILL) ? NutritionConditions.OVERFILL
                : id.equals(RpIds.COND_STOMACH_INJURY) ? NutritionConditions.STOMACH
                : id.equals(RpIds.COND_OVERHYDRATION) ? NutritionConditions.OVERHYDRATION
                : id.equals(RpIds.COND_SCURVY) ? NutritionConditions.SCURVY
                : id.equals(RpIds.COND_KIDNEY_STONES) ? NutritionConditions.KIDNEY
                : id.equals(RpIds.COND_PROTEIN_DEFICIENCY) ? NutritionConditions.PROTEIN
                : id.equals(RpIds.COND_HIGH_PRESSURE) ? NutritionConditions.PRESSURE : -1;
        if (i < 0) return false;
        NutritionConditions.set(m, i, severity, MedicalSettings.get());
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
            for (var d : l.drug.effects()) if (d.effect() == DrugEffect.HYPNOTIC) hypnotic = true;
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
    public DownState down(Entity entity) {
        if (entity instanceof BodyStubEntity stub) {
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
        return m != null && Substances.anyWithdrawal(m, MedicalSettings.get());
    }

    /** Зависим, ломки нет, но тянет: за полсуток до ломки или после острой фазы. На паузе времени — нет. */
    @Override
    public boolean craving(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null || m.timePaused) return false;
        MedicalSettings ms = MedicalSettings.get();
        for (Substance x : Substance.VALUES) {
            if (Substances.dependent(m, x) && !Substances.withdrawal(m, x, ms)
                    && (Substances.craving(m, x, ms)
                    || m.sinceDose[x.ordinal()] >= Substances.onsetSeconds(x, ms) / 2)) return true;
        }
        return false;
    }

    @Override
    public String formerAddiction(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null || m.timePaused) return null;
        for (Substance x : Substance.VALUES)
            if (Substances.formerAddict(m, x)) return x.id;
        return null;
    }

    /** Снимок медсостояния (RP Boss): то же, что пишет сохранение игрока, плюс формат. */
    @Override
    public net.minecraft.nbt.CompoundTag snapshot(ServerPlayer player) {
        MedicalState m = Medical.state(player);
        if (m == null) return null;
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putString("body", "rpmedicine");
        t.putInt("fmt", SNAPSHOT_FORMAT);
        t.put("state", faygolover.rpmedicine.capability.MedicalNbt.write(m));
        return t;
    }

    @Override
    public net.minecraft.nbt.CompoundTag corpseSnapshot(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source) {
        return faygolover.rpmedicine.server.CorpseService.snapshot(player, source);
    }

    /** Вернуть снимок: поднять, если лежит, загрузить, отправить клиенту. Чужой формат — false. */
    @Override
    public boolean restore(ServerPlayer player, net.minecraft.nbt.CompoundTag snapshot) {
        MedicalState m = Medical.state(player);
        if (m == null || snapshot == null || !"rpmedicine".equals(snapshot.getString("body")) || snapshot.getInt("fmt") != SNAPSHOT_FORMAT
                || !snapshot.contains("state")) return false;
        MedicalSettings s = MedicalSettings.get();
        boolean wasDown = m.isDown();
        double tough = m.toughness;
        faygolover.rpmedicine.capability.MedicalNbt.read(m, snapshot.getCompound("state"), s);
        // Живучесть ГМа — не часть снимка: что выставлено сейчас, то и остаётся.
        m.toughness = tough;
        m.forbidden = 0;
        faygolover.rpmedicine.server.Medical.changed(player);
        if (wasDown && !m.isDown()) faygolover.rpmedicine.server.DownedService.onWokeUp(player);
        else if (m.isDown()) faygolover.rpmedicine.server.DownedService.onWentDown(player, m);
        faygolover.rpmedicine.server.SelfSync.forceSync(player);
        return true;
    }

    /** Формат снимка {@link #snapshot}: поднять, если меняется смысл. */
    private static final int SNAPSHOT_FORMAT = 1;

    /** Боевые стимуляторы: стресс медленнее (читает мод психики). */
    @Override
    public double stressResist(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : Math.max(0, Math.min(1, m.effect(DrugEffect.STRESS_RESIST)));
    }

    @Override
    public double antipsychotic(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : m.effect(DrugEffect.ANTIPSYCHOTIC);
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
        return Integrations.lso() && player instanceof ServerPlayer sp
                ? LsoCompat.temperatureOffset(sp) : 0;
    }

    @Override
    public UUID bodyOwner(Entity entity) {
        // Труп уже ничей: владелец возродился, кормить и лечить через тело его нельзя.
        return entity instanceof BodyStubEntity stub && !(stub instanceof faygolover.rpmedicine.entity.CorpseEntity) ? stub.ownerId() : null;
    }

    @Override
    public boolean inHospitalBed(Player player) {
        return BedPose.onBed(player);
    }

    @Override
    public double pain(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : m.pain;
    }

    @Override
    public double sedation(Player player) {
        MedicalState m = Medical.state(player);
        return m == null ? 0 : m.effect(DrugEffect.SEDATION);
    }

    @Override
    public boolean sensation(Player player, String key) {
        if (key == null || key.isEmpty()) return false;
        long until = System.currentTimeMillis() + (long) (MedicalSettings.get().externalSensationSeconds * 1000);
        SENSATIONS.computeIfAbsent(player.getUUID(), k -> new LinkedHashMap<>()).put(key, until);
        Medical.changed(player);
        return true;
    }

    /** Действующие ощущения других модов (просроченные убираются). */
    public static List<String> sensations(Player player) {
        var map = SENSATIONS.get(player.getUUID());
        if (map == null) return List.of();
        long now = System.currentTimeMillis();
        map.values().removeIf(t -> t < now);
        if (map.isEmpty()) {
            SENSATIONS.remove(player.getUUID());
            return List.of();
        }
        return new ArrayList<>(map.keySet());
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
    // ------------------------------------------------------------------ кровь для Гемокинеза (Core 0.17.7)

    /** Доля потерянной крови 0…1. */
    @Override
    public double bloodLoss(Player player) {
        MedicalState m = Medical.state(player);
        if (m == null) return Double.NaN;
        return Math.max(0, 1 - m.bloodFraction(MedicalSettings.get()));
    }

    /** Списать кровь как кровопотерю; физраствор уходит в той же доле. Остановка сердца — обычным путём. */
    @Override
    public boolean drawBlood(Player player, double ml) {
        MedicalState m = Medical.state(player);
        if (m == null || ml <= 0 || m.bloodVolume <= 0) return false;
        double take = Math.min(ml, m.bloodVolume);
        double frac = m.saline / m.bloodVolume;
        m.saline = Math.max(0, m.saline - take * frac);
        m.bloodVolume -= take;
        Medical.changed(player);
        return true;
    }

    /** Вернуть кровь, не больше нормы. */
    @Override
    public boolean returnBlood(Player player, double ml) {
        MedicalState m = Medical.state(player);
        if (m == null || ml <= 0) return false;
        m.bloodVolume = Math.min(Math.max(m.bloodVolume, m.normalBlood(MedicalSettings.get())), m.bloodVolume + ml);
        Medical.changed(player);
        return true;
    }

    /** Внешнее кровотечение ран × 0 на срок (Physiology.tickBlood); раны не заживают, внутреннее идёт. */
    @Override
    public boolean stanchBleeding(Player player, int seconds) {
        MedicalState m = Medical.state(player);
        if (m == null || seconds <= 0) return false;
        m.stanchedUntil = Math.max(m.stanchedUntil, System.currentTimeMillis() + seconds * 1000L);
        Medical.changed(player);
        return true;
    }

    // ------------------------------------------------------------------ анатомический скелет 11 коробок (Core 0.17.11)

    @Override
    public boolean skeletonHandles( net.minecraft.world.entity.LivingEntity entity) {
        return entity instanceof Player || entity instanceof BodyStubEntity;
    }

    @Override
    public int skeletonActiveBoxes(net.minecraft.world.entity.LivingEntity entity) {
        MedicalState m = Medical.state(entity);
        if (m == null) return faygolover.rpcore.api.hitbox.SkeletonBox.ALL_MASK;
        int mask = faygolover.rpcore.api.hitbox.SkeletonBox.ALL_MASK;
        if (!partPresentOrProsthetic(m, BodyPart.RIGHT_UPPER_ARM))
            mask &= ~(faygolover.rpcore.api.hitbox.SkeletonBox.RIGHT_UPPER_ARM.bit() | faygolover.rpcore.api.hitbox.SkeletonBox.RIGHT_LOWER_ARM.bit());
        else if (!partPresentOrProsthetic(m, BodyPart.RIGHT_FOREARM))
            mask &= ~faygolover.rpcore.api.hitbox.SkeletonBox.RIGHT_LOWER_ARM.bit();

        if (!partPresentOrProsthetic(m, BodyPart.LEFT_UPPER_ARM))
            mask &= ~(faygolover.rpcore.api.hitbox.SkeletonBox.LEFT_UPPER_ARM.bit() | faygolover.rpcore.api.hitbox.SkeletonBox.LEFT_LOWER_ARM.bit());
        else if (!partPresentOrProsthetic(m, BodyPart.LEFT_FOREARM))
            mask &= ~faygolover.rpcore.api.hitbox.SkeletonBox.LEFT_LOWER_ARM.bit();

        if (!partPresentOrProsthetic(m, BodyPart.RIGHT_THIGH))
            mask &= ~(faygolover.rpcore.api.hitbox.SkeletonBox.RIGHT_UPPER_LEG.bit() | faygolover.rpcore.api.hitbox.SkeletonBox.RIGHT_LOWER_LEG.bit());
        else if (!partPresentOrProsthetic(m, BodyPart.RIGHT_SHIN))
            mask &= ~faygolover.rpcore.api.hitbox.SkeletonBox.RIGHT_LOWER_LEG.bit();

        if (!partPresentOrProsthetic(m, BodyPart.LEFT_THIGH))
            mask &= ~(faygolover.rpcore.api.hitbox.SkeletonBox.LEFT_UPPER_LEG.bit() | faygolover.rpcore.api.hitbox.SkeletonBox.LEFT_LOWER_LEG.bit());
        else if (!partPresentOrProsthetic(m, BodyPart.LEFT_SHIN))
            mask &= ~faygolover.rpcore.api.hitbox.SkeletonBox.LEFT_LOWER_LEG.bit();

        return mask;
    }

    /** Присутствует ли сама часть тела либо целый протез, установленный на её культе (или выше). */
    public static boolean partPresentOrProsthetic(MedicalState m, BodyPart part) {
        if (!m.part(part).missing) return true;
        BodyPart stump = Limbs.stump(m, part);
        BodyPartState st = m.part(stump);
        return st.prosthesis != BodyPartState.Prosthesis.NONE && !st.prosthesisBroken();
    }

    @Override
    @org.jetbrains.annotations.Nullable
    public faygolover.rpcore.api.hitbox.LyingPose skeletonLyingPose(net.minecraft.world.entity.LivingEntity entity) {
        if (entity instanceof BodyStubEntity stub) {
            if (stub instanceof faygolover.rpmedicine.entity.CorpseEntity c && c.isHanging()) {
                return new faygolover.rpcore.api.hitbox.LyingPose(stub.getYRot(), 0.0, 0.0, true);
            }
            Float dragged = faygolover.rpmedicine.server.CarryService.draggedYaw(stub);
            float yaw = dragged != null ? dragged : stub.getYRot();
            return new faygolover.rpcore.api.hitbox.LyingPose(yaw, 0.9, 0.15, false);
        }
        if (!(entity instanceof Player p)) return null;
        if (p.getVehicle() instanceof faygolover.rpmedicine.entity.MedCartEntity cart) {
            if (!cart.lying()) return null; // в кресле сидит (SITTING)
            return new faygolover.rpcore.api.hitbox.LyingPose(
                    cart.getYRot(), 0.9 + faygolover.rpmedicine.entity.MedCartEntity.HEAD_OFFSET, 0.14, false);
        }
        if (p instanceof ServerPlayer sp) {
            if (faygolover.rpmedicine.hospital.HospitalService.isOnBed(sp)) {
                float yaw = faygolover.rpmedicine.server.DownedService.bedQuarter(sp) * 90.0f;
                return faygolover.rpcore.api.hitbox.LyingPose.onGround(yaw);
            }
            if (!Medical.isDown(sp)) return null;
            Float dragged = faygolover.rpmedicine.server.CarryService.draggedYaw(sp);
            float yaw = dragged != null ? dragged : faygolover.rpmedicine.server.DownedService.lyingYaw(sp);
            if (Float.isNaN(yaw)) yaw = sp.yBodyRot;
            return faygolover.rpcore.api.hitbox.LyingPose.onGround(yaw);
        }
        // На клиенте
        if (BedPose.CLIENT_ON_BED.contains(p.getId()) || faygolover.rpmedicine.client.ClientState.DOWNED.contains(p.getId())) {
            float yaw = faygolover.rpmedicine.client.render.DownedPose.lyingYaw(p);
            return faygolover.rpcore.api.hitbox.LyingPose.onGround(yaw);
        }
        return null;
    }

    @Override
    public int skeletonWeaponStance(net.minecraft.world.entity.LivingEntity entity) {
        return Integrations.weaponStance(entity);
    }
}
