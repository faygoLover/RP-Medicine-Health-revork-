package faygolover.rpmedicine.server;

import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpcore.api.RpIds;
import faygolover.rpmedicine.core.MedicalSettings;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * Капли крови на полу через розетку Core «оставить пятно» (RP Pollution, {@code RP Pollution/docs/02_links.md}). Без
 * поставщика — ничего. Чем сильнее наружное кровотечение, тем чаще капли: стоит — капли копятся в лужу (её сводит
 * Pollution), идёт — цепочка, лежит — лужа под телом.
 */
public final class BloodStains {
    private BloodStains() {}

    /** Накопитель долей капли (временное поле у игрока и у тела-заглушки). */
    public interface Acc {
        double get();

        void set(double v);
    }

    /**
     * Шаг: {@code perMin} — наружное кровотечение со всеми множителями, мл/мин. Возвращает, сколько капель легло.
     */
    public static int drip(ServerLevel level, double x, double y, double z, Acc acc, double perMin, double dt,
                           boolean lying, boolean still, MedicalSettings s, RandomSource rnd) {
        if (perMin >= s.stainMinBleed) spray(level, x, y, z, perMin, dt, lying, rnd);
        if (perMin < s.stainMinBleed || s.stainMlPerDrop <= 0 || !RpCoreAPI.stainsAvailable()) {
            acc.set(0);
            return 0;
        }
        double a = acc.get() + perMin * dt / 60.0 / s.stainMlPerDrop;
        int n = 0;
        while (a >= 1 && n < 16) {
            a -= 1;
            double spread = lying ? 0.35 : still ? 0.15 : 0.25;
            // Сильное кровотечение (27.11: «заливал всё кровью») — капли крупнее и шире.
            float heavy = (float) Math.min(2.5, Math.max(1.0, perMin / 60.0));
            float amount = (lying ? 0.35f : still ? 0.30f : 0.25f) * heavy;
            float radius = (lying ? 0.25f : still ? 0.10f : 0.08f) * heavy;
            if (RpCoreAPI.stain(level, x + jitter(rnd, spread), y + 0.3, z + jitter(rnd, spread), RpIds.STAIN_BLOOD, amount, radius)) n++;
        }
        acc.set(Math.min(a, 1));
        return n;
    }

    private static final net.minecraft.core.particles.ParticleOptions DRIP = new net.minecraft.core.particles.BlockParticleOption(
            net.minecraft.core.particles.ParticleTypes.FALLING_DUST, net.minecraft.world.level.block.Blocks.NETHER_WART_BLOCK.defaultBlockState());
    private static final net.minecraft.core.particles.ParticleOptions MIST = new net.minecraft.core.particles.DustParticleOptions(
            new org.joml.Vector3f(0.45f, 0.02f, 0.02f), 1.2f);

    /**
     * Капли, которые видно в воздухе (27.11: крови было мало и редко). Не зависят от RP Pollution: сколько капель в
     * секунду — от силы кровотечения, мл/мин; у лежачего — у земли.
     */
    public static void spray(ServerLevel level, double x, double y, double z, double perMin, double dt, boolean lying, RandomSource rnd) {
        int n = (int) Math.min(40, Math.ceil(perMin / 12.0 * Math.max(dt, 0.05)));
        if (n <= 0) return;
        double h = lying ? 0.25 : 0.9;
        level.sendParticles(DRIP, x, y + h, z, n, lying ? 0.4 : 0.2, lying ? 0.05 : 0.3, lying ? 0.4 : 0.2, 0.0);
        if (perMin >= 60) level.sendParticles(MIST, x, y + h, z, Math.min(20, n / 2 + 1), 0.25, 0.25, 0.25, 0.0);
    }

    private static double jitter(RandomSource rnd, double r) {
        return (rnd.nextDouble() * 2 - 1) * r;
    }
}
