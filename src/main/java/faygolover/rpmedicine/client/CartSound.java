package faygolover.rpmedicine.client;

import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

import java.util.HashMap;
import java.util.Map;

/**
 * Колёса кресла и каталки: звук по кругу, пока едет, громче на скорости, затихает при остановке. Только клиент —
 * каждый слышит по тому, как кресло движется у него, без пакетов.
 */
public final class CartSound extends AbstractTickableSoundInstance {
    private static final Map<Integer, CartSound> PLAYING = new HashMap<>();
    private final MedCartEntity cart;
    private int still;

    private CartSound(MedCartEntity cart) {
        super(ModSounds.CART_ROLL.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.cart = cart;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.01f;
        this.x = cart.getX();
        this.y = cart.getY();
        this.z = cart.getZ();
    }

    /** Каждый тик кресла на клиенте. */
    public static void tick(MedCartEntity c) {
        if (speed(c) < 0.02) return;
        CartSound s = PLAYING.get(c.getId());
        if (s != null && !s.isStopped()) return;
        s = new CartSound(c);
        PLAYING.put(c.getId(), s);
        Minecraft.getInstance().getSoundManager().play(s);
    }

    private static double speed(MedCartEntity c) {
        double dx = c.getX() - c.xo, dz = c.getZ() - c.zo;
        return Math.sqrt(dx * dx + dz * dz);
    }

    @Override
    public void tick() {
        if (cart.isRemoved()) {
            finish();
            return;
        }
        x = cart.getX();
        y = cart.getY();
        z = cart.getZ();
        double v = speed(cart);
        still = v < 0.01 ? still + 1 : 0;
        if (still > 6) {
            finish();
            return;
        }
        volume = (float) Math.min(0.6, 0.15 + v * 3);
        pitch = (float) (0.85 + Math.min(0.3, v * 2));
    }

    private void finish() {
        stop();
        PLAYING.remove(cart.getId(), this);
    }
}
