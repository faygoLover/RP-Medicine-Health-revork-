package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.core.GameplayEffects;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.Diseases;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Physiology;
import faygolover.rpmedicine.core.StepInput;
import faygolover.rpmedicine.core.StepResult;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.hospital.HospitalService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;

import java.util.SplittableRandom;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Scars;
import faygolover.rpmedicine.core.Substances;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.IvNutrition;
import faygolover.rpmedicine.medcard.MedcardService;
import faygolover.rpmedicine.network.LimbsVisualPacket;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.registry.ModSounds;
import faygolover.rpmedicine.stats.History;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.network.PacketDistributor;

/**
 * Пересчёт физиологии раз в {@code stepTicks} тиков. Игроки распределены по тикам (сдвиг по id),
 * чтобы нагрузка не собиралась в один тик. У здоровых («спящий режим») физиология не считается.
 */
public final class PatientTicker {
    private PatientTicker() {}

    private static final SplittableRandom RANDOM = new SplittableRandom();

    /** Каждый тик игрока на сервере. */
    /** Маска невидимых конечностей: часть отсутствует и протеза нет. */
    public static int limbMask(MedicalState m) {
        return Limbs.missingMask(m);
    }

    /** Разослать видимость конечностей, если изменилась. */
    static void syncLimbs(ServerPlayer sp, MedicalData d) {
        int mask = limbMask(d.state);
        int sleeves = Limbs.sleeveMask(d.state);
        if (mask == d.sentLimbMask && sleeves == d.sentSleeves) return;
        d.sentLimbMask = mask;
        d.sentSleeves = sleeves;
        Network.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> sp),
                new LimbsVisualPacket(sp.getId(), mask, sleeves));
    }

    public static void tickPlayer(ServerPlayer sp) {
        MedicalData d = Medical.data(sp);
        if (d == null) return;
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = d.state;
        if (sp.tickCount % 20 == 0) syncLimbs(sp, d);

        // Ванильное здоровье всегда полное (кроме /kill и пустоты, которые убивают по-настоящему).
        if (!sp.isDeadOrDying() && sp.getHealth() < sp.getMaxHealth()) sp.setHealth(sp.getMaxHealth());

        // Накопители движения.
        if (sp.isSprinting()) d.sprintTicks++;
        if (!Double.isNaN(d.lastX) && sp.onGround()) {
            double dx = sp.getX() - d.lastX;
            double dz = sp.getZ() - d.lastZ;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < 2) d.distance += dist;
        }
        d.lastX = sp.getX();
        d.lastZ = sp.getZ();

        int step = Math.max(1, s.stepTicks);
        int t = ++d.ticks + sp.getId();
        // История состояния для ГМа: снимок раз в 10 секунд (второй этап, п. 11.1).
        if (t % History.PERIOD_TICKS == 0) History.record(sp.server, sp.getUUID(), m);
        if (t % 600 == 0) SurgeryService.tickMask(sp);
        if (t % step != 0) return;

        // На койке здоровый тоже «спит»: множители койки нужны только тому, кто лечится.
        StepInput in = new StepInput(step / 20.0);
        in.traits = Medical.traits(sp);
        in.online = true;
        in.rpTime = RpCoreAPI.timeRunning();
        in.rpScale = RpCoreAPI.rpPerReal();
        in.pauseRpScale = 86400.0 / Math.max(60, RpCoreAPI.dayLengthSeconds());
        in.sprintSeconds = d.sprintTicks / 20.0;
        in.jumps = d.jumps;
        in.distance = d.distance;
        in.suffocating = sp.getAirSupply() <= 0 && (sp.isEyeInFluid(FluidTags.WATER) || sp.isInWall() && !Medical.placedByOthers(sp));
        in.still = d.distance < 0.05 * step || m.isDown();
        in.withering = sp.hasEffect(MobEffects.WITHER);
        HospitalService.applyConditions(d, in, s);
        // Голод, жажда, среда (второй этап, п. 12): своя жажда убывает и у здорового.
        SurvivalService.prepareStep(sp, d, in, in.sprintSeconds);
        VanillaEffects.prepareStep(sp, m, in.dt);
        Substances.applyPerks(m, in.traits, in.rpTime, s);
        SubstanceService.tick(sp, m);
        TraitService.step(sp, d, m, in.traits, in.dt, s);
        // Стимуляторы и адреналин — силы появляются (через розетку выносливости Core).
        if (m.pendingStamina > 0) {
            Integrations.addStamina(sp, (float) m.pendingStamina);
            m.pendingStamina = 0;
        }
        StimService.step(sp, m, in.dt);
        if (t % 600 < step) TraitService.amputeeReminder(sp, d, m, in.traits);
        // «Лицо со шрамом»: стартовые следы — сразу, и здоровому (П11).
        if (in.traits.scarred && !m.scarredApplied) {
            Scars.applyScarredStart(m, s);
            Medical.changed(sp);
        }
        // Естественные болезни: бросок и у «спящего» здорового (docs/18).
        if (s.diseaseNaturalEnabled && in.slow()) {
            in.random = RANDOM.split();
            Diseases.natural(m, in, s);
        }
        // Правила тела других модов (RP Boss через RP Core): маска для ядра.
        BodyRulesService.refresh(sp, m);
        boolean quiet = m.isQuiet(s) && d.distance < 0.01 && in.ambientTempShift == 0;
        if (!quiet) {
            long t0 = System.nanoTime();
            in.random = RANDOM.split();
            double dripBefore = m.salineDripRemaining + m.bloodDripRemaining;
            StepResult r = Physiology.step(m, in, s);
            // Влитое капельницей поит (RP Culinary).
            double infused = dripBefore - (m.salineDripRemaining + m.bloodDripRemaining);
            if (infused > 0) IvNutrition.water(sp, infused);
            // Кашель курильщика — примерно раз в час в сети.
            if (in.traits.smoker && in.random.nextDouble() < s.smokerCoughsPerHour * in.dt / 3600.0)
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), MedcardService.voice(sp,
                        ModSounds.COUGH, ModSounds.COUGH_F), SoundSource.VOICE, 0.8f, 1f);
            // Приступ астмы слышно рядом (признаки для других, 06.11).
            if (m.asthmaAttackSeconds > 0 && in.random.nextDouble() < s.asthmaWheezePerMinute * in.dt / 60.0)
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), MedcardService.voice(sp,
                        ModSounds.GASP, ModSounds.GASP_F), SoundSource.VOICE, 0.7f, 0.9f);
            DownedService.onStep(sp, m, r);
            PainService.onStep(sp, m, r);
            // Кровь на полу (RP Pollution через Core): капли, лужа, лужа под лежачим.
            BloodStains.drip(sp.serverLevel(), sp.getX(), sp.getY(), sp.getZ(), new BloodStains.Acc() {
                public double get() { return d.stainAcc; }
                public void set(double v) { d.stainAcc = v; }
            }, r.externalBleedPerMin, in.dt, m.isDown() || RpCoreAPI.posture(sp) == RpCoreAPI.Posture.LAY, in.still, s, sp.getRandom());
            d.markDirty();
            Profiler.record(System.nanoTime() - t0);
        }
        d.sprintTicks = 0;
        d.jumps = 0;
        d.distance = 0;

        if (d.dirty) {
            d.dirty = false;
            GameplayEffects.Mods mods = GameplayEffects.compute(m, Medical.traits(sp), s);
            EffectsApplier.apply(sp, d, m, mods);
            SelfSync.sync(sp, d, m, mods);
        }
    }

    /** Каждый тик заглушки на сервере: физиология без заживления и восстановления. */
    public static void tickStub(BodyStubEntity stub) {
        MedicalSettings s = MedicalSettings.get();
        if ((stub.tickCount + stub.getId()) % History.PERIOD_TICKS == 0)
            History.record(stub.getServer(), stub.ownerId(), stub.state());
        int step = Math.max(1, s.stepTicks);
        if ((stub.tickCount + stub.getId()) % step != 0) return;
        MedicalState m = stub.state();
        if (m.isQuiet(s)) return;
        long t0 = System.nanoTime();
        StepInput in = new StepInput(step / 20.0);
        in.traits = stub.traits();
        in.online = false;
        in.rpTime = RpCoreAPI.timeRunning();
        in.rpScale = RpCoreAPI.rpPerReal();
        in.pauseRpScale = 86400.0 / Math.max(60, RpCoreAPI.dayLengthSeconds());
        in.still = true;
        in.random = RANDOM.split();
        // Заглушка на койке: заживление у неё не идёт и так (online = false), множители не нужны.
        StepResult r = Physiology.step(m, in, s);
        // Тело лежит всегда: кровь — лужей под ним.
        BloodStains.drip((net.minecraft.server.level.ServerLevel) stub.level(), stub.getX(), stub.getY(), stub.getZ(), new BloodStains.Acc() {
            public double get() { return stub.stainAcc; }
            public void set(double v) { stub.stainAcc = v; }
        }, r.externalBleedPerMin, in.dt, true, true, s, stub.getRandom());
        stub.markChanged();
        if (r.has(StepResult.Event.DIED)) StubService.onStubBrainDeath(stub);
        Profiler.record(System.nanoTime() - t0);
    }
}
