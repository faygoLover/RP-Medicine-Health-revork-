package faygolover.rpmedicine.server;

import faygolover.rpmedicine.capability.MedicalCapability;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.PatientTraits;
import faygolover.rpmedicine.entity.BodyStubEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.integration.CoreCompat;

/** Единая точка доступа к медицинскому состоянию игрока или заглушки на сервере. */
public final class Medical {
    private Medical() {}

    /** Состояние «пациента»: игрок или заглушка офлайн-игрока; для остальных сущностей — null. */
    @Nullable
    public static MedicalState state(@Nullable Entity e) {
        if (e instanceof Player p) {
            MedicalData d = MedicalCapability.get(p);
            return d != null ? d.state : null;
        }
        if (e instanceof BodyStubEntity stub) return stub.state();
        return e == null ? null : CorpseService.foreignState(e);
    }

    @Nullable
    public static MedicalData data(@Nullable Player p) {
        return p == null ? null : MedicalCapability.get(p);
    }

    public static boolean isPatient(@Nullable Entity e) {
        return e instanceof Player || e instanceof BodyStubEntity || CorpseService.isCorpse(e);
    }

    public static PatientTraits traits(Entity e) {
        if (e instanceof Player p) return CoreCompat.traits(p);
        if (e instanceof BodyStubEntity stub) return stub.traits();
        return PatientTraits.NONE;
    }

    /** Пометить, что состояние изменилось (нужна синхронизация и, для заглушки, сохранение снимка). */
    public static void changed(Entity e) {
        if (e instanceof Player p) {
            MedicalData d = MedicalCapability.get(p);
            if (d != null) d.markDirty();
        } else if (e instanceof BodyStubEntity stub) {
            stub.markChanged();
        } else {
            CorpseService.foreignChanged(e);
        }
    }

    /**
     * Человека ставит на место не он сам, а мод: везут в кресле или на каталке, тащат волоком, лежит на койке.
     * Его тело при этом может пройти сквозь край блока (дверная рама, перемычка) — это не удушье (G3, Ж5).
     */
    public static boolean placedByOthers(@Nullable Entity e) {
        if (e == null) return false;
        if (e.getVehicle() instanceof MedCartEntity || CarryService.isCarried(e)) return true;
        MedicalData d = e instanceof Player p ? data(p) : null;
        return d != null && d.bedPos != null;
    }

    /** Лежит ли человек. Заглушка — тело офлайн-игрока — всегда считается лежачей. */
    public static boolean isDown(@Nullable Entity e) {
        if (e instanceof BodyStubEntity) return true;
        MedicalState m = state(e);
        return m != null && m.isDown();
    }

    /** Отметить урон по пациенту (для правила «в бою — прогресс-бар»). */
    public static void markHurt(Entity e) {
        long now = e.level().getGameTime();
        if (e instanceof Player p) {
            MedicalData d = MedicalCapability.get(p);
            if (d != null) d.lastHurtTick = now;
        } else if (e instanceof BodyStubEntity stub) {
            stub.lastHurtTick = now;
        }
    }

    public static long lastHurtTick(Entity e) {
        if (e instanceof Player p) {
            MedicalData d = MedicalCapability.get(p);
            return d != null ? d.lastHurtTick : Long.MIN_VALUE / 2;
        }
        if (e instanceof BodyStubEntity stub) return stub.lastHurtTick;
        return Long.MIN_VALUE / 2;
    }

    /**
     * Уровень «Медицины»: свой уровень от команды ГМа {@code skill} (остаётся только без RP Perks — с ним
     * уровень переносится в Perks при входе), иначе навык RP Core: с RP Perks — по перкам и уровню ГМа,
     * без него — максимальный.
     */
    public static int medicineLevel(Player p) {
        MedicalData d = MedicalCapability.get(p);
        if (d != null && d.skillOverride >= 0) return d.skillOverride;
        return CoreCompat.medicineLevel(p);
    }

    /** Вход: уровень, выставленный раньше командой RP Medicine, переезжает в RP Perks (если он стоит). */
    public static void migrateSkill(Player p) {
        MedicalData d = MedicalCapability.get(p);
        if (d == null || d.skillOverride < 0 || !CoreCompat.medicineManaged()) return;
        if (CoreCompat.setMedicine(p, d.skillOverride)) d.skillOverride = -1;
    }
}
