package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Steve starts beatboxing a disc, stops (seconds 0), or only listens to one ({@link #LISTEN}). Only which disc and how well he
 * knows it: the tune is picked out of the disc in each player's own game (client/beatbox), and the seed makes it the same phrase
 * for everybody.
 */
public record BeatPayload(int entity, Identifier disc, int seed, float skill, int seconds) implements CustomPacketPayload {
    public static final int LISTEN = -1;
    public static final CustomPacketPayload.Type<BeatPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "beatbox"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BeatPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BeatPayload::entity, Identifier.STREAM_CODEC, BeatPayload::disc, ByteBufCodecs.INT, BeatPayload::seed,
            ByteBufCodecs.FLOAT, BeatPayload::skill, ByteBufCodecs.VAR_INT, BeatPayload::seconds, BeatPayload::new);

    @Override
    public Type<BeatPayload> type() {
        return TYPE;
    }
}
