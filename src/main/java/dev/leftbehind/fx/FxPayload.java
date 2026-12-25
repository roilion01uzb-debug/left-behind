package dev.leftbehind.fx;

import dev.leftbehind.LeftBehind;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A screen effect sent from the server to one player's client. */
public record FxPayload(int kind, float value) implements CustomPacketPayload {
    /** How strongly Herobrine is aware of you, 0 to 1. Drives the dark vignette. */
    public static final int DREAD = 0;
    /** TV static over the screen, for this many ticks. */
    public static final int STATIC = 1;
    /** Two white eyes, for this many ticks. */
    public static final int EYES = 2;
    /** The screen cuts to black, for this many ticks. */
    public static final int BLACKOUT = 3;
    /** The picture shakes, for this many ticks. */
    public static final int SHAKE = 4;
    /** Start one of the mod's music cues (the value is the cue number in {@code Score}) in place of the game's music. */
    public static final int MUSIC = 5;
    /** Black bars top and bottom for a cutscene, for this many ticks (0 lets them slide away now). */
    public static final int CINEMA = 6;
    /** The screen goes white and comes back, over this many ticks. */
    public static final int WHITE = 7;
    /** Nothing Left: the world comes apart on this screen (only here; nothing is changed on the server), over this many seconds. */
    public static final int UNMAKE = 8;
    /** Nothing Left, afterwards: 1 puts nothing over the screen, 0 takes it away. */
    public static final int VOID = 9;
    /** The credits for an ending (the value is the ending's number in {@code Endings.Kind}). */
    public static final int CREDITS = 10;
    /** How strongly something unseen is near you, 0 to 1 (the edges darken, the drone rises). */
    public static final int PRESENCE = 11;
    /** Something passes the edge of the screen: the value is the side (negative left, positive right). */
    public static final int EDGE = 12;
    /** Everything goes quiet for this many ticks: the sign that something is about to happen. */
    public static final int HUSH = 13;

    public static final CustomPacketPayload.Type<FxPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FxPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FxPayload::kind, ByteBufCodecs.FLOAT, FxPayload::value, FxPayload::new);

    @Override
    public Type<FxPayload> type() {
        return TYPE;
    }
}
