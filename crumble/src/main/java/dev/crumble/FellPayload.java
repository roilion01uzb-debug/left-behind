package dev.crumble;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** A tree starts to fall: what it is made of (places and block states) and how it goes over. */
public record FellPayload(Topple how, BlockPos[] places, int[] states) implements CustomPacketPayload {
    public static final Type<FellPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("crumble", "fell"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FellPayload> CODEC = StreamCodec.of((buf, p) -> {
        vec(buf, p.how.foot());
        vec(buf, p.how.dir());
        buf.writeFloat(p.how.length());
        buf.writeFloat(p.how.end());
        buf.writeFloat(p.how.gap());
        buf.writeVarInt(p.places.length);
        for (int i = 0; i < p.places.length; i++) {
            buf.writeBlockPos(p.places[i]);
            buf.writeVarInt(p.states[i]);
        }
    }, buf -> {
        Topple how = new Topple(vec(buf), vec(buf), buf.readFloat(), buf.readFloat(), buf.readFloat());
        int n = Math.min(buf.readVarInt(), Trees.MOST_LOGS + Trees.MOST_LEAVES);
        BlockPos[] places = new BlockPos[n];
        int[] states = new int[n];
        for (int i = 0; i < n; i++) {
            places[i] = buf.readBlockPos();
            states[i] = buf.readVarInt();
        }
        return new FellPayload(how, places, states);
    });

    private static void vec(RegistryFriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 vec(RegistryFriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    @Override
    public Type<FellPayload> type() {
        return TYPE;
    }
}
