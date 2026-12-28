package dev.leftbehind.face;

import dev.leftbehind.LeftBehind;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * What one character's face and body should do, sent to everyone who can see them.
 *
 * @param entityId  whose face
 * @param kind      {@link #MOOD} (how he looks while nothing else is going on), {@link #FEEL} (for a while, then back to
 *                  the mood) or {@link #GESTURE}
 * @param value     the {@link Emotion} or {@link Gesture} id
 * @param strength  0 to 100
 * @param ticks     how long a FEEL lasts
 */
public record FacePayload(int entityId, int kind, int value, int strength, int ticks) implements CustomPacketPayload {
    public static final int MOOD = 0;
    public static final int FEEL = 1;
    public static final int GESTURE = 2;
    /** Dancing for the next ticks: value is the tempo in tenths of a beat a minute, strength thousandths of a beat into the dance. */
    public static final int DANCE = 3;

    public static final CustomPacketPayload.Type<FacePayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "face"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FacePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FacePayload::entityId,
            ByteBufCodecs.VAR_INT, FacePayload::kind,
            ByteBufCodecs.VAR_INT, FacePayload::value,
            ByteBufCodecs.VAR_INT, FacePayload::strength,
            ByteBufCodecs.VAR_INT, FacePayload::ticks,
            FacePayload::new);

    @Override
    public Type<FacePayload> type() {
        return TYPE;
    }
}
