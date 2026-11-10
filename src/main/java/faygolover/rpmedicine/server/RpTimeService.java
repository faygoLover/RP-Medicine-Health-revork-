package faygolover.rpmedicine.server;

import faygolover.rpcore.api.event.RpTimeSkipEvent;
import faygolover.rpcore.api.event.RpTimeSkipOfflineEvent;
import faygolover.rpmedicine.capability.MedicalNbt;
import faygolover.rpmedicine.core.Healing;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.integration.CoreNutrition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Время RP ({@code /rptime} RP Core, итоговый дизайн §6.2) — вместо прежних {@code /rpmedicine time add} и
 * {@code food add}. Прокрутка: раны — заживление, жгут, некроз, сепсис, лекарства ({@link Healing#fastForward});
 * голод — только без мода питания (с RP Culinary его крутит он сам). Вышедшие игроки — их тела (заглушки);
 * голод им прокручивается при входе.
 */
public final class RpTimeService {
    private RpTimeService() {}

    public static void onSkip(RpTimeSkipEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        MedicalSettings s = MedicalSettings.get();
        if (e.wounds()) {
            MedicalState m = Medical.state(sp);
            if (m != null) {
                Healing.fastForward(m, e.seconds(), skipRpPerReal(), skipHealFactor(sp, s, e.sleeping()), s);
                Medical.changed(sp);
            }
        }
        if (e.food() && CoreNutrition.provider() == null) SurvivalService.advance(sp, e.hours());
    }

    /**
     * Кто спит для ускорения ночи (RP Time, Core {@code RpSleepCountEvent}): клиническая смерть не считается; без
     * сознания (обморок, нокдаун, наркоз) держит ночь — иначе его время до подъёма пролетит почти мгновенно;
     * на больничной койке — спит.
     */
    public static void onSleepCount(faygolover.rpcore.api.event.RpSleepCountEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        MedicalState m = Medical.state(sp);
        if (m != null && m.down == MedicalState.Down.CLINICAL) e.setCount(faygolover.rpcore.api.event.RpSleepCountEvent.Count.IGNORED);
        else if (m != null && m.isUnconscious()) e.setCount(faygolover.rpcore.api.event.RpSleepCountEvent.Count.BLOCKS);
        else if (faygolover.rpmedicine.hospital.BedPose.onBed(sp)) e.setCount(faygolover.rpcore.api.event.RpSleepCountEvent.Count.SLEEPING);
    }

    /**
     * Проснулся после сна сидя или лёжа (RP Core {@code /sleep}): иногда «отлежал» — лёгкая боль в мышцах шеи и спины,
     * руки или ноги (ступень «боль в мышцах»), проходит за {@code numbMinutes} или от обезболивающего. Уже болит — не трогаем.
     */
    public static void onPostureWake(faygolover.rpcore.api.event.RpPostureWakeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        MedicalSettings s = MedicalSettings.get();
        if (e.posture() == faygolover.rpcore.api.RpCoreAPI.Posture.HOSPITAL_BED) return;
        if (faygolover.rpcore.api.RpCoreAPI.hasTrait(sp, new net.minecraft.resources.ResourceLocation("rpneeds", "unfussy"))) return;
        if (e.seconds() < s.numbMinSleepSeconds || sp.getRandom().nextDouble() >= s.numbChance) return;
        MedicalState m = Medical.state(sp);
        if (m == null) return;
        faygolover.rpmedicine.core.BodyPart[] parts = {faygolover.rpmedicine.core.BodyPart.CHEST, faygolover.rpmedicine.core.BodyPart.CHEST,
                faygolover.rpmedicine.core.BodyPart.RIGHT_ARM, faygolover.rpmedicine.core.BodyPart.LEFT_ARM,
                faygolover.rpmedicine.core.BodyPart.RIGHT_LEG, faygolover.rpmedicine.core.BodyPart.LEFT_LEG};
        faygolover.rpmedicine.core.BodyPartState ps = m.part(parts[sp.getRandom().nextInt(parts.length)]);
        if (ps.missing || ps.prosthesis != faygolover.rpmedicine.core.BodyPartState.Prosthesis.NONE || ps.muscle > 0) return;
        ps.muscle = 1;
        // Треть полного сна в кровати: доля RP-суток (1/36 — при сутках 3 ч 5 минут).
        ps.muscleSeconds = Math.max(30, faygolover.rpcore.api.RpCoreAPI.dayLengthSeconds() * s.numbDayShare);
        Medical.changed(sp);
        String where = ps.part.kind == faygolover.rpmedicine.core.BodyPart.Kind.ARM ? "arm"
                : ps.part.kind == faygolover.rpmedicine.core.BodyPart.Kind.LEG ? "leg" : "back";
        var body = faygolover.rpcore.api.RpCoreAPI.body();
        if (body == null || !body.sensation(sp, "rpmedicine.sense.numb_" + where))
            sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("rpmedicine.sense.numb_" + where), true);
    }

    /** Заживление за прокрутку: где лежит и спит ли (как в шаге), перки и возраст. Тела вышедших — без бонусов. */
    private static double skipHealFactor(ServerPlayer sp, MedicalSettings s, boolean sleeping) {
        var d = Medical.data(sp);
        double k = faygolover.rpmedicine.integration.CoreCompat.healingFactor(sp, s);
        var prof = faygolover.rpcore.api.RpCoreAPI.profile(sp);
        if (prof.filled()) k *= faygolover.rpcore.api.BodyNorms.ageHealing(prof.age());
        if (d == null) return k;
        if (d.bedPos != null) k *= s.bedHealFactor;
        return k * SurvivalService.restFactor(sp, d, s, sleeping);
    }

    /** RP-секунд в реальной секунде прокрутки: события несут реальные секунды, пересчитанные по длине суток (без скорости). */
    private static double skipRpPerReal() {
        return 86400.0 / faygolover.rpcore.api.RpCoreAPI.dayLengthSeconds();
    }

    public static void onSkipOffline(RpTimeSkipOfflineEvent e) {
        MedicalSettings s = MedicalSettings.get();
        double seconds = e.seconds();
        double hours = e.hours();
        // Голод вышедшего живёт в игроке (ванильная сытость, LSO, RP Culinary), а не в теле: снимется при входе.
        e.count(forOffline(e.server(), s, m -> {
            if (e.wounds()) Healing.fastForward(m, seconds, skipRpPerReal(), s);
            if (e.food()) SurvivalService.advanceOffline(m, hours);
        }));
    }

    /** Вышедшие игроки с заглушкой: загруженные тела и снимки незагруженных. Возвращает, скольких обработал. */
    static int forOffline(MinecraftServer server, MedicalSettings s, Consumer<MedicalState> action) {
        StubRegistry reg = StubRegistry.get(server);
        int n = 0;
        for (UUID owner : reg.owners()) {
            StubRegistry.Record r = reg.get(owner);
            if (r == null) continue;
            ServerLevel level = server.getLevel(r.dimension);
            Entity e = level != null ? level.getEntity(r.entityId) : null;
            if (e instanceof BodyStubEntity stub) {
                action.accept(stub.state());
                stub.markChanged();
            } else {
                MedicalState m = new MedicalState(s);
                MedicalNbt.read(m, r.snapshot.getCompound("Medical"), s);
                action.accept(m);
                CompoundTag snap = r.snapshot.copy();
                snap.put("Medical", MedicalNbt.write(m));
                r.snapshot = snap;
                reg.setDirty();
            }
            n++;
        }
        return n;
    }
}
