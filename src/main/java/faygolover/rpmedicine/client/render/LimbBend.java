package faygolover.rpmedicine.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Tuple;

import java.lang.reflect.Method;
import java.util.Optional;

/** Сгиб локтя и колена из BendyLib (эмоции): через отражение, без жёсткой зависимости от мода. */
final class LimbBend {
    private LimbBend() {}

    /** Сустав, точек от начала координат конечности. */
    static final float ELBOW = 4, KNEE = 6;

    private static boolean init;
    private static Method optCuboid, activeMutator, getBend, getBendAxis;
    private static Class<?> bendable;

    /** {угол, ось} или null — конечность прямая либо мода нет. */
    static float[] read(ModelPart part) {
        if (!init) {
            init = true;
            try {
                Class<?> acc = Class.forName("io.github.kosmx.bendylib.ModelPartAccessor");
                Class<?> mut = Class.forName("io.github.kosmx.bendylib.MutableCuboid");
                bendable = Class.forName("io.github.kosmx.bendylib.impl.BendableCuboid");
                activeMutator = mut.getMethod("getActiveMutator");
                getBend = bendable.getMethod("getBend");
                getBendAxis = bendable.getMethod("getBendAxis");
                optCuboid = acc.getMethod("optionalGetCuboid", ModelPart.class, int.class);
            } catch (Throwable ignored) {
                optCuboid = null;
            }
        }
        if (optCuboid == null) return null;
        try {
            Optional<?> opt = (Optional<?>) optCuboid.invoke(null, part, 0);
            if (opt.isEmpty()) return null;
            Tuple<?, ?> tup = (Tuple<?, ?>) activeMutator.invoke(opt.get());
            if (tup == null || !bendable.isInstance(tup.getB())) return null;
            float angle = (float) getBend.invoke(tup.getB());
            return angle == 0 ? null : new float[]{angle, (float) getBendAxis.invoke(tup.getB())};
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Середина конечности по X, точек: рука смещена от своей оси, тонкая — вдвое меньше. */
    static float center(boolean arm, boolean left, boolean slim) {
        return !arm ? 0 : (left ? 1 : -1) * (slim ? 0.5f : 1);
    }

    /** Повернуть вокруг сустава: начало координат уже на его высоте, {@code x} — середина конечности ({@link #center}). */
    static void rotate(PoseStack pose, float[] bend, float x) {
        if (bend == null) return;
        pose.translate(x / 16, 0, 0);
        pose.mulPose(Axis.YP.rotation(-bend[1]));
        pose.mulPose(Axis.XP.rotation(bend[0]));
        pose.mulPose(Axis.YP.rotation(bend[1]));
        pose.translate(-x / 16, 0, 0);
    }
}
