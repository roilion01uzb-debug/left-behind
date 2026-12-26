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
    /** The death stare: entity = who stares, a = length in ticks, b = his Form. */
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
    /** The picture slips for a = ticks: you see double, as if somebody looked through your eyes with you. */
    public static final int FRAMES = 6;
    /** He starts writing a command: entity = who, a = chance of a feint, b = chance of nothing, x = the seed (its bits), y = the command, z = the player's id, name = the player's name. */
    public static final int COMMAND = 7;
    /** How a command ended: entity = who, a = a Casting.End. */
    public static final int COMMAND_END = 8;
    /** How the death stare ended: a = 1 if you were still looking. */
    public static final int STARE_END = 9;
    /** The ground glows where lightning is about to hit: x/y/z, a = ticks until it does. */
    public static final int MARK = 10;
    /** He comes apart where he is and stands somewhere else: entity = who. */
    public static final int STEP_OUT = 11;
    /** One phrase in his voice: name = which. */
    public static final int WHISPER = 12;
    /** His command block breaks for good: entity = who. */
    public static final int SHATTER = 13;
    /** What you see breaks like a pane: a = how hard, 0..1. */
    public static final int GLASS = 14;
    /** Eyes open in the sky: a = for how many ticks, x/y/z = where he is (NaN if it doesn't matter). */
    public static final int SKY = 15;
    /** The ground splits from entity's feet to x/y/z, and opens after a = ticks. */
    public static final int CRACK = 16;
    /** Your head is turned to entity. */
    public static final int TURN = 17;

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
