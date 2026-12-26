package dev.leftbehind.client.today;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.today.ShaderPayload;
import java.lang.reflect.Method;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Looks at Iris once a second and tells the server when the light changed, so Steve can see it too. Iris is asked by name
 * (reflection), so nothing breaks when it isn't there or changes.
 */
public final class ShaderWatch {
    private ShaderWatch() {}

    private static @Nullable ShaderPayload sent;
    private static boolean ready;
    private static @Nullable Object api;
    private static @Nullable Method inUse;
    private static @Nullable Method config;
    private static @Nullable Method packName;

    private static void find() {
        ready = true;
        if (!FabricLoader.getInstance().isModLoaded("iris")) return;
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = type.getMethod("getInstance").invoke(null);
            inUse = type.getMethod("isShaderPackInUse");
            config = Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig");
            packName = config.getReturnType().getMethod("getShaderPackName");
        } catch (ReflectiveOperationException | LinkageError e) {
            LeftBehind.LOGGER.info("Steve can't tell which shaders are on with this version of Iris ({}).", e.toString());
        }
    }

    public static void reset() {
        sent = null;
    }

    public static void tick(Minecraft client) {
        if (client.player == null || client.player.tickCount % 20 != 5 || !ClientPlayNetworking.canSend(ShaderPayload.TYPE)) return;
        if (!ready) find();
        ShaderPayload now = look();
        if (now.equals(sent)) return;
        sent = now;
        ClientPlayNetworking.send(now);
    }

    private static ShaderPayload look() {
        if (api == null || inUse == null) return new ShaderPayload(false, false, "");
        try {
            boolean on = Boolean.TRUE.equals(inUse.invoke(api));
            String pack = "";
            if (on && config != null && packName != null) {
                Object name = packName.invoke(config.invoke(null));
                if (name instanceof Optional<?> o && o.isPresent()) pack = String.valueOf(o.get());
            }
            return new ShaderPayload(true, on, pack.length() > ShaderPayload.LONGEST ? pack.substring(0, ShaderPayload.LONGEST) : pack);
        } catch (ReflectiveOperationException | RuntimeException e) {
            api = null;
            return new ShaderPayload(true, false, "");
        }
    }
}
