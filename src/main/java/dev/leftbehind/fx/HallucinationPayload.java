package dev.leftbehind.fx;

import dev.leftbehind.LeftBehind;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Something only one player sees: a figure standing somewhere it can't be. The client puts a body there that
 * nobody else has, and takes it away when the player looks at it too long, walks towards it, or after a while.
 *
 * @param kind  0 to 3: one of the witnesses ({@link dev.leftbehind.dream.Witnesses.Who} order); 4: him
 * @param state for a witness, how they look ({@link dev.leftbehind.entity.dream.Witness} states)
 * @param ticks how long it stays at most
 */
public record HallucinationPayload(int kind, int state, double x, double y, double z, float yaw, int ticks) implements CustomPacketPayload {
    public static final int HIM = 4;
    /** As a kind: take every figure away now. */
    public static final int CLEAR = -1;
    /** A bit on the state: this one stays while you look at it and walk up to it, until its time is over. */
    public static final int STEADY = 0x100;
    /** Gone the moment you look straight at it. */
    public static final int SHY = 0x200;
    /** Him at the end of the light: a dark shape and his eyes, staring. Look back for a second and a half and he goes. */
    public static final int DARK = 0x400;

    public static final CustomPacketPayload.Type<HallucinationPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "hallucination"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HallucinationPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HallucinationPayload::kind,
            ByteBufCodecs.VAR_INT, HallucinationPayload::state,
            ByteBufCodecs.DOUBLE, HallucinationPayload::x,
            ByteBufCodecs.DOUBLE, HallucinationPayload::y,
            ByteBufCodecs.DOUBLE, HallucinationPayload::z,
            ByteBufCodecs.FLOAT, HallucinationPayload::yaw,
            ByteBufCodecs.VAR_INT, HallucinationPayload::ticks,
            HallucinationPayload::new);

    @Override
    public Type<HallucinationPayload> type() {
        return TYPE;
    }
}
