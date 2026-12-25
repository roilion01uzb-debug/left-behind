package dev.dread.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * One effect, sent from the server to a client. What the numbers mean depends on {@link #kind}.
 *
 * @param kind   one of the constants below
 * @param entity the entity it is about, or -1
 * @param a      first number (ticks, a level...)
 * @param b      second number
 * @param x      a place, or NaN
 * @param name   an animation name, or ""
 */
public record DreadPayload(int kind, int entity, float a, float b, double x, double y, double z, String name) implements CustomPacketPayload {
    /** The kill-anger stare: entity = who stares, a = length in ticks. */
    public static final int STARE = 0;
    /** Something unseen is near: a = level 0..1, x/y/z = where it is (NaN if nowhere in particular). */
    public static final int PRESENCE = 1;
    /** Stop every effect on this player now. */
    public static final int STOP = 2;
    /** Play a named animation on an entity: name = the clip, a = speed. */
    public static final int ANIMATE = 3;
    /** A lightning bolt that only this client sees, at x/y/z: a = 1 for blinding. */
    public static final int BOLT = 4;
    /** An entity takes its dark shadow form: a = ticks (0 lets it go). */
    public static final int SHADOW = 5;
    /** A quick haunting jolt: the screen stutters for a = ticks. */
    public static final int FRAMES = 6;

    public static final Type<DreadPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("dread", "fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DreadPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.kind);
                buf.writeVarInt(p.entity);
                buf.writeFloat(p.a);
                buf.writeFloat(p.b);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                ByteBufCodecs.STRING_UTF8.encode(buf, p.name);
            },
            buf -> new DreadPayload(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), ByteBufCodecs.STRING_UTF8.decode(buf)));

    public static DreadPayload of(int kind, int entity, float a) {
        return new DreadPayload(kind, entity, a, 0.0F, Double.NaN, Double.NaN, Double.NaN, "");
    }

    @Override
    public Type<DreadPayload> type() {
        return TYPE;
    }
}
