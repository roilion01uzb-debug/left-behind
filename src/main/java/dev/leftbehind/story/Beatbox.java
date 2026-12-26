package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SanityStage;
import dev.leftbehind.memory.SteveMemory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Steve beatboxes while he works. He knows the two discs there were in his day, "cat" and "13", and only one of them is a tune.
 * Any other disc he learns by listening: play it near him and he picks it up, a bit off the first time and better every
 * time after. It stops the moment somebody speaks or something is wrong, and that silence says more than a warning would.
 */
public final class Beatbox {
    static final Identifier CAT = Identifier.withDefaultNamespace("music_disc.cat");
    static final Identifier THIRTEEN = Identifier.withDefaultNamespace("music_disc.13");
    /** Discs without a tune, and what he says about them instead. */
    private static final Map<Identifier, String> NOT_A_SONG = Map.of(THIRTEEN, "box_13", Identifier.withDefaultNamespace("music_disc.11"), "box_11",
            Identifier.withDefaultNamespace("music_disc.5"), "box_5");
    private static final String KNOWN = "beatbox:";
    /** Seconds of a disc he has to hear before he has the tune. */
    private static final int LISTEN = 40;
    private static final double EARSHOT = 24;

    private static long until;
    private static @Nullable BlockPos jukebox;
    private static @Nullable Identifier playing;
    /** What he beatboxed last, and when it ended. */
    private static @Nullable Identifier last;
    private static long ended;

    private Beatbox() {}

    public static void reset() {
        until = 0;
        jukebox = null;
        playing = null;
        last = null;
    }

    /** True while he beatboxes. */
    public static boolean active(OriginalSteve steve) {
        return steve.level().getGameTime() < until;
    }

    /** True while he listens to a disc. */
    public static boolean listening() {
        return jukebox != null;
    }

    /** Every disc he can hum, by the id of its sound. */
    public static List<Identifier> repertoire(SteveMemory memory) {
        List<Identifier> out = new ArrayList<>(List.of(CAT));
        for (String key : memory.habitKeys()) {
            if (!key.startsWith(KNOWN)) continue;
            Identifier id = Identifier.tryParse(key.substring(KNOWN.length()));
            if (id != null && !out.contains(id)) out.add(id);
        }
        return out;
    }

    /** Once a second. */
    public static void second(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        long now = level.getGameTime();
        listen(level, steve, memory, now);
        if (active(steve)) {
            if (jukebox != null || SteveVoice.isSpeaking(steve) || !peaceful(level, steve, memory) && now - memory.counter("spoke_at") > 20 * 20) stop(steve);
            return;
        }
        if (now < memory.counter("beatbox_asked") && !SteveVoice.isSpeaking(steve) && jukebox == null) {
            memory.setCounter("beatbox_asked", 0);
            perform(level, steve, memory, choose(steve, memory), 15);
            return;
        }
        if (memory.counter("cd_beatbox") == 0) memory.setCounter("cd_beatbox", now + 20 * 90);
        if (now < memory.counter("cd_beatbox") || jukebox != null || !peaceful(level, steve, memory) || !company(level, steve)) return;
        if (now < memory.counter("hush_until") || now - memory.counter("spoke_at") < 20 * 15 || steve.getRandom().nextInt(12) != 0) return;
        Identifier disc = choose(steve, memory);
        perform(level, steve, memory, disc, 12 + steve.getRandom().nextInt(7));
    }

    private static boolean company(ServerLevel level, OriginalSteve steve) {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.distanceToSqr(steve) < 18 * 18) return true;
        return false;
    }

    /** Nobody is talking, hurt or after him, and nothing has gone quiet around you. */
    private static boolean peaceful(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        return steve.isAlive() && !steve.down() && !steve.isSleeping() && !steve.isUnderWater() && steve.getTarget() == null && !memory.mood().inEpisode()
                && steve.getHealth() > steve.getMaxHealth() * 0.4f && memory.sanityStage() != SanityStage.UNEASY && !memory.sanityStage().atMost(SanityStage.FRAYING)
                && !dev.leftbehind.talk.Talk.inConversation(level.getGameTime()) && !SteveVoice.isSpeaking(steve) && !Scenes.busy()
                && !dev.leftbehind.dream.Aftermath.withdrawn() && !dev.leftbehind.dream.Crossing.dreaming(level) && StoryDirector.activeHerobrine() == null;
    }

    /** The last one he learned won't leave his head. */
    private static Identifier choose(OriginalSteve steve, SteveMemory memory) {
        RandomSource random = steve.getRandom();
        List<Identifier> learned = repertoire(memory);
        Identifier fresh = Identifier.tryParse(memory.learned.getOrDefault("beatbox_last", ""));
        if (fresh != null && learned.contains(fresh) && random.nextInt(5) < 3) return fresh;
        return learned.get(random.nextInt(learned.size()));
    }

    /** Starts beatboxing: for the choice above, a command and the tests. */
    public static void perform(ServerLevel level, OriginalSteve steve, SteveMemory memory, Identifier disc, int seconds) {
        long now = level.getGameTime();
        int heard = memory.habit(KNOWN + disc);
        float skill = disc.equals(CAT) || heard >= 3 ? 1f : heard == 2 ? 0.8f : 0.5f;
        // A disc he has only heard once he knows the start of.
        seconds = Math.round(seconds * (0.4f + 0.6f * skill));
        last = disc;
        until = ended = now + seconds * 20L;
        memory.setCounter("cd_beatbox", until + 20 * (240 + steve.getRandom().nextInt(300)));
        send(level, steve, new BeatPayload(steve.getId(), disc, steve.getRandom().nextInt(), skill, seconds));
        LeftBehind.LOGGER.info("Steve beatboxes {} ({} s, knows it {})", disc, seconds, skill);
    }

    /** "Beatbox something." The last one he learned, or cat. */
    public static void asked(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        memory.setCounter("cd_beatbox", 0);
        memory.setCounter("beatbox_asked", level.getGameTime() + 20 * 12);
    }

    /** "What's that you're beatboxing?" Shows you the disc's name. False if he hasn't beatboxed for a minute. */
    public static boolean tell(ServerPlayer you) {
        if (last == null || you.level().getGameTime() > ended + 20 * 60) return false;
        Identifier disc = last;
        you.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).listElements()
                .filter(song -> song.value().soundEvent().value().location().equals(disc)).findFirst()
                .ifPresent(song -> you.sendOverlayMessage(Component.translatable("leftbehind.beatbox.name", song.value().description())));
        return true;
    }

    /** "Stop beatboxing." Not today, then. */
    public static void askedToStop(OriginalSteve steve, SteveMemory memory) {
        stop(steve);
        memory.setCounter("cd_beatbox", steve.level().getGameTime() + 24000);
    }

    public static void stop(OriginalSteve steve) {
        if (!active(steve) || !(steve.level() instanceof ServerLevel level)) return;
        until = 0;
        ended = level.getGameTime();
        send(level, steve, new BeatPayload(steve.getId(), CAT, 0, 0f, 0));
    }

    private static void send(ServerLevel level, OriginalSteve steve, BeatPayload payload) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(steve) < 48 * 48 && ServerPlayNetworking.canSend(p, BeatPayload.TYPE)) ServerPlayNetworking.send(p, payload);
        }
    }

    // ---- listening ---------------------------------------------------------------------------------------------

    private static void listen(ServerLevel level, OriginalSteve steve, SteveMemory memory, long now) {
        JukeboxSong song = null;
        BlockPos at = null;
        BlockPos feet = steve.blockPosition();
        for (int x = feet.getX() - 16 >> 4; x <= feet.getX() + 16 >> 4; x++) {
            for (int z = feet.getZ() - 16 >> 4; z <= feet.getZ() + 16 >> 4; z++) {
                if (!level.hasChunk(x, z)) continue;
                for (BlockEntity e : level.getChunk(x, z).getBlockEntities().values()) {
                    if (e instanceof JukeboxBlockEntity box && box.getSongPlayer().isPlaying() && box.getBlockPos().distSqr(feet) < EARSHOT * EARSHOT) {
                        song = box.getSongPlayer().getSong();
                        at = box.getBlockPos();
                    }
                }
            }
        }
        jukebox = at;
        if (song == null) {
            playing = null;
            return;
        }
        Identifier id = song.soundEvent().value().location();
        boolean started = !id.equals(playing);
        playing = id;
        if (started) memory.setCounter("beatbox_ear", 0);
        String unsung = NOT_A_SONG.get(id);
        boolean his = id.equals(CAT) || unsung != null;
        boolean knows = his || memory.habit(KNOWN + id) > 0;
        // Finding the tune takes a moment. While the disc plays there's time for it, and later he can start at once.
        if (started && unsung == null) send(level, steve, new BeatPayload(steve.getId(), id, 0, 0f, BeatPayload.LISTEN));
        if (steve.getTarget() == null && !steve.work().busy() && steve.distanceToSqr(Vec3.atCenterOf(at)) < 12 * 12) {
            steve.getLookControl().setLookAt(at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5);
        }
        long ear = memory.addCounter("beatbox_ear", 1);
        if (ear >= 6 && ear <= 25 && !knows) WitBook.say(steve, "disc_new", Manners.Why.QUIP, 120);
        if (ear >= 25 && ear <= 50 && unsung != null) WitBook.say(steve, unsung, Manners.Why.QUIP, 120);
        if (ear % 15 == 10 && unsung == null) Manners.gesture(steve, "nod");
        if (his || ear != Math.min(LISTEN, Math.max(10, (int) song.lengthInSeconds() * 2 / 3))) return;
        int times = memory.observe(KNOWN + id);
        memory.learned.put("beatbox_last", id.toString());
        memory.setDirty();
        LeftBehind.LOGGER.info("Steve has heard {} {} times now", id, times);
        if (times == 1) {
            // He can't wait to try it.
            memory.setCounter("cd_beatbox", now + 20 * 40);
            WitBook.say(steve, "disc_learned", Manners.Why.NEED, 600);
        }
    }
}
