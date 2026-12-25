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
 * @param now      the one thing to do next, and how Steve is
 * @param notice   how much Herobrine has noticed this player, 0 to 100, for the bar
 * @param him      the same in words: how close he is, why, and what helps
 * @param happened what has happened lately, newest first, with why and what the player did about it
 * @param rules    what to do about each kind of thing that has happened to them so far
 * @param steve    what he wears and carries, what he's doing, how far along he is
 * @param crossings the crossings so far and what to have ready for the next one
 */
public record JournalPayload(String focus, List<String> ids, int seen, List<Component> now, int notice, List<Component> him,
                             List<Component> happened, List<Component> rules, List<Component> steve, List<Component> crossings)
        implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<JournalPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "journal"));
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> LINES = ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list());
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, JournalPayload::focus,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), JournalPayload::ids,
            ByteBufCodecs.VAR_INT, JournalPayload::seen,
            LINES, JournalPayload::now,
            ByteBufCodecs.VAR_INT, JournalPayload::notice,
            LINES, JournalPayload::him,
            LINES, JournalPayload::happened,
            LINES, JournalPayload::rules,
            LINES, JournalPayload::steve,
            LINES, JournalPayload::crossings,
            JournalPayload::new);

    @Override
    public Type<JournalPayload> type() {
        return TYPE;
    }
}
