package dev.crumble.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;

/** What Crumble asks Iris, if it is there. */
final class ShaderPacks {
    private static final BooleanSupplier SHADOWS = ask("isRenderingShadowPass");

    private ShaderPacks() {}

    /** Is it only drawing the world's shadows right now, and not the picture? */
    static boolean drawingShadows() {
        return SHADOWS.getAsBoolean();
    }

    /** Tells Iris to draw this as it draws see-through entities. */
    static void translucent(RenderPipeline pipeline) {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            api.getMethod("assignPipeline", RenderPipeline.class, program).invoke(api.getMethod("getInstance").invoke(null), pipeline, program.getField("ENTITIES_TRANSLUCENT").get(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            dev.crumble.Crumble.LOG.warn("Iris doesn't know Crumble's dust", e);
        }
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
