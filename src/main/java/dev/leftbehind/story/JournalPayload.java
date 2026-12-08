package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The journal, sent to the book screen: which entries the world has found (in the order they were found; the text
 * comes from {@link Journal} on the client), how many of them this player had already seen, and the pages the server
 * writes fresh every time ("where things stand", and Steve's own progress).
 *
 * @param focus    an entry to open straight away, or "" for the first page
 * @param ids      unlocked entries, oldest first
 * @param seen     how many of those this player saw last time (the rest are new)
 * @param overview where things stand, the crossings, what to have ready
 * @param steve    what he wears and carries, what he's doing, how far along he is
 */
public record JournalPayload(String focus, List<String> ids, int seen, List<Component> overview, List<Component> steve)
        implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<JournalPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "journal"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, JournalPayload::focus,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), JournalPayload::ids,
            ByteBufCodecs.VAR_INT, JournalPayload::seen,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), JournalPayload::overview,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), JournalPayload::steve,
            JournalPayload::new);

    @Override
    public Type<JournalPayload> type() {
        return TYPE;
    }
}
