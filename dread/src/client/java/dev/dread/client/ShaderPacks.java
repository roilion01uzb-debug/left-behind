package dev.dread.client;

import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;

/** What Dread asks Iris, if it is there. */
public final class ShaderPacks {
    private static final BooleanSupplier ON = ask("isShaderPackInUse");
    private static final BooleanSupplier SHADOWS = ask("isRenderingShadowPass");

    private ShaderPacks() {}

    /** Is the world drawn by a shader pack? */
    public static boolean on() {
        return ON.getAsBoolean();
    }

    /** Is it only drawing the world's shadows right now, and not the picture? */
    public static boolean drawingShadows() {
        return SHADOWS.getAsBoolean();
    }

    private static BooleanSupplier ask(String question) {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return () -> false;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            var method = api.getMethod(question);
            return () -> {
                try {
                    return (boolean) method.invoke(iris);
                } catch (ReflectiveOperationException e) {
                    return false;
                }
            };
        } catch (ReflectiveOperationException e) {
            return () -> false;
        }
    }
}
