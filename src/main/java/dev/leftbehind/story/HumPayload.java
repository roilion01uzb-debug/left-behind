package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Steve starts humming a disc, stops (seconds 0), or only listens to one ({@link #LISTEN}). Only which disc and how well he
 * knows it: the tune is picked out of the disc in each player's own game (client/hum), and the seed makes it the same phrase
 * for everybody.
 */
public record HumPayload(int entity, Identifier disc, int seed, float skill, int seconds) implements CustomPacketPayload {
    public static final int LISTEN = -1;
    public static final CustomPacketPayload.Type<HumPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "hum"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HumPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HumPayload::entity, Identifier.STREAM_CODEC, HumPayload::disc, ByteBufCodecs.INT, HumPayload::seed,
            ByteBufCodecs.FLOAT, HumPayload::skill, ByteBufCodecs.VAR_INT, HumPayload::seconds, HumPayload::new);

    @Override
    public Type<HumPayload> type() {
        return TYPE;
    }
}
