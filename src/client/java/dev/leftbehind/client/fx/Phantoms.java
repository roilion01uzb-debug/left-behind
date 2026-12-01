package dev.leftbehind.client.fx;

import dev.leftbehind.dream.Witnesses;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.dream.Witness;
import dev.leftbehind.fx.HallucinationPayload;
import dev.leftbehind.registry.ModEntities;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The figures only you see. Each one is a body that exists on your screen and nowhere else: the server never knew
 * it. It goes if you stare at it, if you walk up to it, or when it has stood there long enough.
 */
public final class Phantoms {
    private record Phantom(LivingEntity body, long until) {}

    private static final List<Phantom> ACTIVE = new ArrayList<>();
    private static int nextId = -1_000_000;
    private static final java.util.Map<Integer, Integer> STARED = new java.util.HashMap<>();

    private Phantoms() {}

    public static void receive(HallucinationPayload payload) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null) return;
        LivingEntity body;
        if (payload.kind() == HallucinationPayload.HIM) {
            body = new Herobrine(ModEntities.HEROBRINE, level);
        } else {
            Witness w = new Witness(ModEntities.WITNESS, level);
            w.setWho(Witnesses.Who.of(payload.kind()));
            w.setWitnessState(payload.state());
            w.setEyes(payload.state() == Witness.POSSESSED ? 20 : 6);
            w.setPhantom(true);
            body = w;
        }
        body.setId(nextId--);
        body.setNoGravity(true);
        body.snapTo(payload.x(), payload.y(), payload.z(), payload.yaw(), 0f);
        body.setYHeadRot(payload.yaw());
        body.setYBodyRot(payload.yaw());
        level.addEntity(body);
        ACTIVE.add(new Phantom(body, level.getGameTime() + payload.ticks()));
    }

    public static void tick(Minecraft client) {
        ClientLevel level = client.level;
        if (ACTIVE.isEmpty()) return;
        if (level == null || client.player == null) {
            ACTIVE.clear();
            STARED.clear();
            return;
        }
        Iterator<Phantom> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Phantom p = it.next();
            LivingEntity body = p.body();
            body.setDeltaMovement(Vec3.ZERO);
            Vec3 eye = client.player.getEyePosition();
            Vec3 to = body.position().add(0, 1.2, 0).subtract(eye);
            double d = to.length();
            boolean looked = d > 0.1 && client.player.getViewVector(1f).dot(to.scale(1 / d)) > Math.cos(Math.toRadians(8));
            int stared = looked ? STARED.merge(body.getId(), 1, Integer::sum) : STARED.getOrDefault(body.getId(), 0);
            if (level.getGameTime() > p.until() || d < 9 || stared > 30 || body.level() != level) {
                for (int i = 0; i < 12; i++) {
                    level.addParticle(ParticleTypes.LARGE_SMOKE, body.getX() + (level.getRandom().nextDouble() - 0.5) * 0.6,
                            body.getY() + level.getRandom().nextDouble() * 1.8, body.getZ() + (level.getRandom().nextDouble() - 0.5) * 0.6, 0, 0.02, 0);
                }
                level.removeEntity(body.getId(), Entity.RemovalReason.DISCARDED);
                STARED.remove(body.getId());
                it.remove();
            }
        }
    }

    public static void reset() {
        ACTIVE.clear();
        STARED.clear();
    }

    public static int count() {
        return ACTIVE.size();
    }
}
