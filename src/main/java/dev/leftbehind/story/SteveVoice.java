package dev.leftbehind.story;

import dev.leftbehind.talk.SpeechPayload;
import dev.leftbehind.talk.VoiceIndex;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * Everything Steve (and Herobrine) says goes through here.
 * A line shows above the speaker's head, and as a subtitle on the screen of everyone close enough to hear
 * (in chat instead, for players without the mod). Lines from one speaker queue up so they never talk over themselves.
 */
public final class SteveVoice {
    public static final int STEVE_COLOR = 0x55FFFF;
    public static final int HEROBRINE_COLOR = 0xBBBBBB;
    private static final double HEARING = 40.0;
    /** How far a shout carries. */
    private static final double SHOUTING = 160.0;
    private static final java.util.Set<String> SHOUTED = new java.util.HashSet<>();

    /** voiceText is what the recording says, when that differs from the text (a line with the player's name in it). */
    private record Queued(Entity speaker, String name, int color, String line, @Nullable String voiceText, @Nullable String voiceKey) {}

    private static final Map<Integer, Deque<Queued>> QUEUES = new HashMap<>();
    private static final Map<Integer, Long> BUSY_UNTIL = new HashMap<>();

    private SteveVoice() {}

    /** How long it takes to get a line out: the typing on screen plus a breath. */
    public static int speakingTicks(String line) {
        return Mth.clamp(Math.round(line.length() / 1.6f) + 26, 34, 200);
    }

    public static void say(Entity speaker, String name, int color, String line) {
        say(speaker, name, color, line, line);
    }

    public static void say(Entity speaker, String name, int color, String line, @Nullable String voiceText) {
        say(speaker, name, color, line, voiceText, null);
    }

    /** Someone else's line, in their own recorded voice: voiceKey is the speaker folder ("rana", "rana_p"). */
    public static void sayAs(Entity speaker, String name, int color, String line, String voiceKey) {
        say(speaker, name, color, line, line, voiceKey);
    }

    /** The last few lines anyone said, newest last: for the game tests. */
    public static final Deque<String> RECENT = new java.util.concurrent.ConcurrentLinkedDeque<>();

    private static void say(Entity speaker, String name, int color, String line, @Nullable String voiceText, @Nullable String voiceKey) {
        if (!(speaker.level() instanceof ServerLevel level) || line.isBlank()) return;
        // In the last fight he has better things to talk about than chickens.
        if (speaker instanceof dev.leftbehind.entity.OriginalSteve && dev.leftbehind.dream.LastFight.active() && !dev.leftbehind.dream.Script.speaking()) return;
        RECENT.addLast(name + ": " + line);
        while (RECENT.size() > 24) RECENT.pollFirst();
        if (speaker instanceof dev.leftbehind.entity.OriginalSteve steve && voiceKey == null && "Steve".equals(name)) {
            Manners.remember(dev.leftbehind.memory.SteveMemory.get(level.getServer()), voiceText == null ? line : voiceText, level.getGameTime());
            Humming.stop(steve);
        }
        int id = speaker.getId();
        Deque<Queued> queue = QUEUES.get(id);
        if (level.getGameTime() < BUSY_UNTIL.getOrDefault(id, 0L) || (queue != null && !queue.isEmpty())) {
            queue = QUEUES.computeIfAbsent(id, k -> new ArrayDeque<>());
            if (queue.size() < 6) queue.addLast(new Queued(speaker, name, color, line, voiceText, voiceKey));
            return;
        }
        emit(level, speaker, name, color, line, voiceText, voiceKey);
    }

    private static String voiceOf(String name) {
        return "???".equals(name) ? VoiceIndex.HEROBRINE : VoiceIndex.STEVE;
    }

    /** Drops anything he was still going to say, so the next line comes out right away. */
    public static void interrupt(Entity speaker) {
        QUEUES.remove(speaker.getId());
        BUSY_UNTIL.remove(speaker.getId());
    }

    public static boolean isSpeaking(Entity speaker) {
        Deque<Queued> queue = QUEUES.get(speaker.getId());
        return speaker.level().getGameTime() < BUSY_UNTIL.getOrDefault(speaker.getId(), 0L) || (queue != null && !queue.isEmpty());
    }

    private static void emit(ServerLevel level, Entity speaker, String name, int color, String line, @Nullable String voiceText, @Nullable String voiceKey) {
        String voice = VoiceIndex.sound(voiceKey != null ? voiceKey : voiceOf(name), voiceText);
        if ("Steve".equals(name)) Haunt.steveSaid(line, voice);
        // His face and hands go with what he says.
        if ("Steve".equals(name)) dev.leftbehind.face.Expression.spoke(speaker, line, WitBook.tone(line).name());
        // With a recording, he isn't done until the recording is, plus a breath.
        int speaking = voice.isEmpty() ? speakingTicks(line) : Math.max(VoiceIndex.ticks(voice) + 12, 30);
        BUSY_UNTIL.put(speaker.getId(), level.getGameTime() + speaking);
        SpeechPayload payload = new SpeechPayload(speaker.getId(), name, color, line, Math.max(speaking, speakingTicks(line)) + 50, SpeechPayload.SPOKEN, voice);
        Component chat = Component.literal(name + ": ").withStyle(s -> s.withColor(TextColor.fromRgb(color)))
                .append(Component.literal(line).withStyle(ChatFormatting.WHITE));
        double reach = SHOUTED.remove(line) ? SHOUTING : HEARING;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(speaker) > reach * reach) continue;
            // Players with the mod see it above his head and as a subtitle; chat is only for anyone without it.
            if (ServerPlayNetworking.canSend(player, SpeechPayload.TYPE)) ServerPlayNetworking.send(player, payload);
            else player.sendSystemMessage(chat);
        }
    }

    /** Runs every tick: lets queued lines out once the previous one is finished. */
    public static void tick(MinecraftServer server) {
        if (QUEUES.isEmpty()) return;
        Iterator<Map.Entry<Integer, Deque<Queued>>> it = QUEUES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Deque<Queued>> entry = it.next();
            Deque<Queued> queue = entry.getValue();
            if (queue.isEmpty()) {
                it.remove();
                continue;
            }
            Queued next = queue.peekFirst();
            if (next.speaker().isRemoved() || !(next.speaker().level() instanceof ServerLevel level)) {
                it.remove();
                continue;
            }
            if (level.getGameTime() < BUSY_UNTIL.getOrDefault(entry.getKey(), 0L)) continue;
            queue.pollFirst();
            emit(level, next.speaker(), next.name(), next.color(), next.line(), next.voiceText(), next.voiceKey());
        }
    }

    public static void reset() {
        QUEUES.clear();
        BUSY_UNTIL.clear();
        SHOUTED.clear();
    }

    // ---- shortcuts ------------------------------------------------------------------

    /** Called out across a distance: "Over here!" */
    public static void shout(Entity steve, RandomSource random, String... lines) {
        String line = fresh(steve, random, lines);
        SHOUTED.add(line);
        steve(steve, line);
    }

    public static void steve(Entity steve, String line) {
        say(steve, "Steve", STEVE_COLOR, line);
    }

    /** A line whose recording says something slightly different (no name, for instance), or null for no recording. */
    public static void steve(Entity steve, String line, @Nullable String voiceText) {
        say(steve, "Steve", STEVE_COLOR, line, voiceText);
    }

    /** One of these: one he hasn't said yet, or else the one he said longest ago. */
    public static void steve(Entity steve, RandomSource random, String... lines) {
        steve(steve, fresh(steve, random, lines));
    }

    private static String fresh(Entity steve, RandomSource random, String[] lines) {
        if (!(steve.level() instanceof ServerLevel level)) return lines[random.nextInt(lines.length)];
        return Manners.freshest(dev.leftbehind.memory.SteveMemory.get(level.getServer()), random, java.util.List.of(lines));
    }

    /** Several lines in a row, as one thing said. */
    public static void steveLines(Entity steve, Iterable<String> lines) {
        for (String line : lines) steve(steve, line);
    }

    public static void herobrine(Entity herobrine, String line) {
        say(herobrine, "???", HEROBRINE_COLOR, line);
    }

    /** Only the given player hears it, as a voice in their head: a subtitle, no bubble. */
    public static void whisper(ServerPlayer player, @Nullable Entity from, String name, int color, String line) {
        whisper(player, from, name, color, line, true);
    }

    /** As above; with voiced false only the words show, because the sound is being played some other way. */
    public static void whisper(ServerPlayer player, @Nullable Entity from, String name, int color, String line, boolean voiced) {
        whisper(player, from, name, color, line, voiced ? VoiceIndex.sound(voiceOf(name), line) : "");
    }

    /** A whisper in someone else's recorded voice. */
    public static void whisperAs(ServerPlayer player, @Nullable Entity from, String name, int color, String line, String voiceKey) {
        whisper(player, from, name, color, line, VoiceIndex.sound(voiceKey, line));
    }

    private static void whisper(ServerPlayer player, @Nullable Entity from, String name, int color, String line, String voice) {
        int ticks = Math.max(speakingTicks(line), VoiceIndex.ticks(voice) + 12) + 50;
        if (ServerPlayNetworking.canSend(player, SpeechPayload.TYPE)) {
            ServerPlayNetworking.send(player, new SpeechPayload(from == null ? -1 : from.getId(), name, color, line, ticks, SpeechPayload.WHISPER, voice));
            return;
        }
        player.sendSystemMessage(Component.literal(name + ": ").withStyle(s -> s.withColor(TextColor.fromRgb(color)))
                .append(Component.literal(line).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
    }

    public static void whisper(ServerPlayer player, String name, String line) {
        whisper(player, null, name, STEVE_COLOR, line);
    }
}
