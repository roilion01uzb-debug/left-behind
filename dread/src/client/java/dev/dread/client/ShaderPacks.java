package dev.dread.client;

import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;

/** The one thing Dread asks Iris, if it is there: whether the world is being drawn now or only its shadows. */
public final class ShaderPacks {
    private static final BooleanSupplier SHADOWS = find();

    private ShaderPacks() {}

    public static boolean drawingShadows() {
        return SHADOWS.getAsBoolean();
    }

    private static BooleanSupplier find() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return () -> false;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            var ask = api.getMethod("isRenderingShadowPass");
            return () -> {
                try {
                    return (boolean) ask.invoke(iris);
                } catch (ReflectiveOperationException e) {
                    return false;
                }
            };
        } catch (ReflectiveOperationException e) {
            return () -> false;
        }
    }
}
