package faygolover.rpmedicine.client.geo;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Родные звуки предметов LR Tactical (п. 32): у его анимаций есть ключи звуков (достать, открыть, колпачок, укол…).
 * Каждый тик клиента смотрим, какая анимация играет у предмета в руке ({@link FirstPersonGeo#playing}), и играем
 * звуки, время которых прошло с прошлого тика. Слышит сам игрок — как в оригинале, звук идёт от рук.
 */
public final class GeoSounds {
    private GeoSounds() {}

    private static GeoAnim.Clip lastClip;
    private static float lastT;

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            lastClip = null;
            return;
        }
        ItemStack main = mc.player.getMainHandItem();
        GeoLibrary.Entry e = FirstPersonGeo.entry(main);
        if (e == null) {
            lastClip = null;
            return;
        }
        FirstPersonGeo.Playing pl = FirstPersonGeo.playing(e, main, System.currentTimeMillis());
        GeoAnim.Clip clip = pl.clip();
        float t = pl.t();
        // Новая анимация или петля пошла заново — звуки с начала.
        float from = clip == lastClip && t >= lastT ? lastT : -0.001f;
        lastClip = clip;
        lastT = t;
        if (clip == null || clip.sounds.isEmpty() || t <= from) return;
        for (GeoAnim.Sound s : clip.sounds) {
            if (s.t() > from && s.t() <= t)
                mc.level.playLocalSound(mc.player.getX(), mc.player.getEyeY() - 0.3, mc.player.getZ(), SoundEvent.createVariableRangeEvent(s.id()),
                        SoundSource.PLAYERS, 1.0f, 1.0f, false);
        }
    }
}
