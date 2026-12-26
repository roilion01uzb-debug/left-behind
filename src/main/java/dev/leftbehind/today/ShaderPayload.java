package dev.leftbehind.today;

import dev.leftbehind.LeftBehind;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A player's game tells Steve what light it is drawn in: whether Iris is there, whether shaders are on, and which pack. */
public record ShaderPayload(boolean iris, boolean on, String pack) implements CustomPacketPayload {
    public static final int LONGEST = 128;
    public static final CustomPacketPayload.Type<ShaderPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "shaders"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShaderPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ShaderPayload::iris, ByteBufCodecs.BOOL, ShaderPayload::on, ByteBufCodecs.stringUtf8(LONGEST), ShaderPayload::pack, ShaderPayload::new);

    @Override
    public Type<ShaderPayload> type() {
        return TYPE;
    }
}
