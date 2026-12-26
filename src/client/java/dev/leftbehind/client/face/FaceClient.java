package dev.leftbehind.client.face;

import com.mojang.blaze3d.platform.NativeImage;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.FacePayload;
import dev.leftbehind.face.Gesture;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** Keeps every face in view: what the server said, the textures they are drawn with, and their clocks. */
public final class FaceClient {
    private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final Map<Integer, SteveFace> FACES = new HashMap<>();
    private static final Map<Integer, Painted> TEXTURES = new HashMap<>();
    private static @Nullable FacePainter painter;
    private static boolean painterFailed;
    private static int age;

    private static final class Painted {
        final Identifier id;
        final DynamicTexture texture;
        int key = -1;

        Painted(int entityId, FacePainter painter) {
            id = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "face/" + entityId);
            texture = new DynamicTexture(() -> "Left Behind face " + entityId, painter.size(), painter.size(), false);
            painter.whole(texture.getPixels());
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
    }

    private FaceClient() {}

    public static int age() {
        return age;
    }

    public static SteveFace face(int entityId) {
        return FACES.computeIfAbsent(entityId, k -> new SteveFace());
    }

    public static void receive(FacePayload p) {
        SteveFace f = face(p.entityId());
        switch (p.kind()) {
            case FacePayload.MOOD -> {
                f.mood = Emotion.byId(p.value());
                f.moodStrength = p.strength() / 100.0F;
            }
            case FacePayload.FEEL -> f.feel(Emotion.byId(p.value()), p.strength() / 100.0F, p.ticks(), age);
            case FacePayload.GESTURE -> {
                Gesture g = Gesture.byId(p.value());
                if (g != null) f.gesture(g, age);
            }
            case FacePayload.DANCE -> f.dance(p.value() / 10.0F, p.strength() / 1000.0F, p.ticks(), age);
            default -> { }
        }
    }

    public static void tick(Minecraft client) {
        if (client.level == null) {
            reset();
            return;
        }
        if (client.isPaused()) return;
        age++;
        LipSync.tick();
        for (Iterator<Map.Entry<Integer, SteveFace>> it = FACES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, SteveFace> e = it.next();
            Entity entity = client.level.getEntity(e.getKey());
            if (entity instanceof LivingEntity living && !entity.isRemoved()) {
                e.getValue().tick(living, age);
            } else if (age - e.getValue().lastSeen > 600) {
                it.remove();
                Painted p = TEXTURES.remove(e.getKey());
                if (p != null) client.getTextureManager().release(p.id);
            }
        }
    }

    /** His skin with this face painted on it, or null if the skin couldn't be read (then he wears it as it is). */
    public static @Nullable Identifier texture(int entityId, FaceFrame frame) {
        FacePainter painter = painter();
        if (painter == null) return null;
        Painted p = TEXTURES.computeIfAbsent(entityId, id -> new Painted(id, painter));
        int key = frame.key();
        if (key != p.key) {
            NativeImage pixels = p.texture.getPixels();
            if (pixels == null) return null;
            painter.paint(frame, pixels);
            p.texture.upload();
            p.key = key;
        }
        return p.id;
    }

    private static @Nullable FacePainter painter() {
        if (painter != null || painterFailed) return painter;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(SKIN); NativeImage skin = NativeImage.read(in)) {
            painter = new FacePainter(skin);
        } catch (Exception e) {
            painterFailed = true;
            LeftBehind.LOGGER.warn("Couldn't read Steve's skin for his face", e);
        }
        return painter;
    }

    public static void reset() {
        FACES.clear();
        Minecraft mc = Minecraft.getInstance();
        for (Painted p : TEXTURES.values()) mc.getTextureManager().release(p.id);
        TEXTURES.clear();
        painter = null;
        painterFailed = false;
        LipSync.reset();
    }
}
