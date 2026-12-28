package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SanityStage;
import dev.leftbehind.memory.SteveMemory;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Steve and music: he listens, nods along, and when he knows a disc he dances to it a little, in time with it. He never makes
 * any music himself. "Cat" and "13" he has known since the old days. Any other disc is new to him the first time, and after
 * most of a minute of it he knows it.
 */
public final class Discs {
    private static final Identifier CAT = Identifier.withDefaultNamespace("music_disc.cat");
    /** Discs that aren't songs, and what he says about them. */
    private static final Map<Identifier, String> NOT_A_SONG = Map.of(Identifier.withDefaultNamespace("music_disc.13"), "disc_13",
            Identifier.withDefaultNamespace("music_disc.11"), "disc_11", Identifier.withDefaultNamespace("music_disc.5"), "disc_5");
    /** How fast a disc goes, in beats a minute, and when its first beat falls, in seconds. */
    public record Beat(float tempo, float first) {}

    private static final Map<String, Beat> BEATS = Map.ofEntries(
            Map.entry("blocks", new Beat(110.01f, 0.02f)),
            Map.entry("bounce", new Beat(134.01f, 0.02f)),
            Map.entry("cat", new Beat(112f, 0f)),
            Map.entry("chirp", new Beat(109.86f, 0.02f)),
            Map.entry("creator", new Beat(108f, 0.28f)),
            Map.entry("creator_music_box", new Beat(110.99f, 0.46f)),
            Map.entry("far", new Beat(129.98f, 0.46f)),
            Map.entry("lava_chicken", new Beat(78.51f, 0.4f)),
            Map.entry("mall", new Beat(114.99f, 0f)),
            Map.entry("mellohi", new Beat(90.75f, 0.66f)),
            Map.entry("otherside", new Beat(91.99f, 0f)),
            Map.entry("pigstep", new Beat(85f, 0.36f)),
            Map.entry("precipice", new Beat(136f, 0.04f)),
            Map.entry("relic", new Beat(136f, 0.38f)),
            Map.entry("stal", new Beat(105f, 0.02f)),
            Map.entry("strad", new Beat(93.99f, 0.02f)),
            Map.entry("tears", new Beat(98.58f, 0.04f)),
            Map.entry("wait", new Beat(114f, 0.52f)),
            Map.entry("ward", new Beat(107f, 0.02f)));
    /** For discs nobody has counted: from other mods, or newer than this one. */
    private static final Beat ANY = new Beat(104, 0);
    private static final String HEARD = "disc:";
    /** Seconds of a disc he has to hear before he knows it. */
    private static final int LISTEN = 40;
    private static final double EARSHOT = 24;

    private static @Nullable Identifier playing;
    /** When the disc started, in game time, and until when he dances, or rests. */
    private static long started, until;
    private static boolean dancing;
    /** Seconds somebody has been standing there watching him dance. */
    private static int watched;

    private Discs() {}

    public static void reset() {
        playing = null;
        dancing = false;
    }

    /** What his body needs to dance in time: the tempo, and how many beats of the disc have gone by. Null if he isn't dancing. */
    public static float @Nullable [] dance(OriginalSteve steve) {
        if (!dancing || playing == null) return null;
        Beat beat = beat(playing);
        float seconds = (steve.level().getGameTime() - started) / 20f - beat.first;
        return new float[] {beat.tempo, Math.max(0, seconds * beat.tempo / 60)};
    }

    private static Beat beat(Identifier disc) {
        return disc.getNamespace().equals("minecraft") ? BEATS.getOrDefault(disc.getPath().replace("music_disc.", ""), ANY) : ANY;
    }

    /** Nobody is hurt or after him, he has nothing to do, and nothing has gone quiet around you. */
    private static boolean carefree(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        return steve.isAlive() && !steve.down() && !steve.isSleeping() && !steve.isInWater() && steve.getTarget() == null && !steve.work().busy()
                && !memory.mood().inEpisode() && steve.getHealth() > steve.getMaxHealth() * 0.4f
                && memory.sanityStage() != SanityStage.UNEASY && !memory.sanityStage().atMost(SanityStage.FRAYING)
                && !dev.leftbehind.talk.Talk.inConversation(level.getGameTime()) && !Scenes.busy()
                && !dev.leftbehind.dream.Aftermath.withdrawn() && !dev.leftbehind.dream.Crossing.dreaming(level) && StoryDirector.activeHerobrine() == null;
    }

    /** He dances for a while, stands about for a while, and stops altogether when he notices you've been watching. */
    private static void feet(ServerLevel level, OriginalSteve steve, SteveMemory memory, Identifier disc, long ear) {
        long now = level.getGameTime();
        if (NOT_A_SONG.containsKey(disc) || !knows(memory, disc) || !carefree(level, steve, memory)) {
            dancing = false;
            until = Math.max(until, now + 60);
            return;
        }
        if (dancing) {
            watched = level.players().stream().anyMatch(p -> p.distanceToSqr(steve) < 36 && steve.isLookingAtMe(p, 0.05, false, true, steve.getEyeY())) ? watched + 1 : 0;
            if (watched >= 8 && WitBook.say(steve, "dance_caught", Manners.Why.QUIP, 600)) {
                dancing = false;
                until = now + 20 * 12;
                return;
            }
        }
        if (now < until || ear < 4) return;
        dancing = !dancing;
        watched = 0;
        until = now + 20 * (dancing ? 24 + steve.getRandom().nextInt(20) : 8 + steve.getRandom().nextInt(10));
    }

    /** True while he hears a disc. */
    public static boolean listening() {
        return playing != null;
    }

    /** True if he has heard this disc before. */
    public static boolean knows(SteveMemory memory, Identifier disc) {
        return disc.equals(CAT) || NOT_A_SONG.containsKey(disc) || memory.habit(HEARD + disc) > 0;
    }

    /** "What song is this?" Shows you the name of the disc that's playing. False if none is. */
    public static boolean tell(ServerPlayer you) {
        if (playing == null) return false;
        Identifier disc = playing;
        you.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).listElements()
                .filter(song -> song.value().soundEvent().value().location().equals(disc)).findFirst()
                .ifPresent(song -> you.sendOverlayMessage(Component.translatable("record.nowPlaying", song.value().description())));
        return true;
    }

    private static @Nullable JukeboxBlockEntity jukebox(ServerLevel level, BlockPos feet) {
        for (int x = feet.getX() - 24 >> 4; x <= feet.getX() + 24 >> 4; x++) {
            for (int z = feet.getZ() - 24 >> 4; z <= feet.getZ() + 24 >> 4; z++) {
                if (!level.hasChunk(x, z)) continue;
                for (BlockEntity e : level.getChunk(x, z).getBlockEntities().values()) {
                    if (e instanceof JukeboxBlockEntity box && box.getSongPlayer().isPlaying() && box.getBlockPos().distSqr(feet) < EARSHOT * EARSHOT) return box;
                }
            }
        }
        return null;
    }

    /** Once a second. */
    public static void second(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        JukeboxBlockEntity box = jukebox(level, steve.blockPosition());
        JukeboxSong song = box == null ? null : box.getSongPlayer().getSong();
        if (song == null) {
            playing = null;
            dancing = false;
            return;
        }
        Identifier disc = song.soundEvent().value().location();
        long start = level.getGameTime() - box.getSongPlayer().getTicksSinceSongStarted();
        if (!disc.equals(playing) || Math.abs(start - started) > 40) {
            memory.setCounter("disc_ear", 0);
            until = 0;
            dancing = false;
        }
        playing = disc;
        started = start;
        boolean free = steve.getTarget() == null && !steve.work().busy() && !SteveVoice.isSpeaking(steve);
        long ear = memory.addCounter("disc_ear", 1);
        feet(level, steve, memory, disc, ear);
        if (free && ear % 9 < 4 && steve.distanceToSqr(Vec3.atCenterOf(box.getBlockPos())) < 12 * 12) {
            steve.getLookControl().setLookAt(box.getBlockPos().getX() + 0.5, box.getBlockPos().getY() + 0.8, box.getBlockPos().getZ() + 0.5);
        }
        String unsung = NOT_A_SONG.get(disc);
        if (free && !dancing && ear % 15 == 10 && unsung == null) Manners.gesture(steve, "nod");
        if (ear >= 6 && ear <= 25 && !knows(memory, disc)) WitBook.say(steve, "disc_new", Manners.Why.QUIP, 120);
        if (ear >= 6 && ear <= 25 && memory.habit(HEARD + disc) == 1) WitBook.say(steve, "disc_again", Manners.Why.QUIP, 120);
        if (ear >= 25 && ear <= 50 && unsung != null) WitBook.say(steve, unsung, Manners.Why.QUIP, 120);
        if (disc.equals(CAT) || unsung != null || ear != Math.min(LISTEN, Math.max(10, (int) song.lengthInSeconds() * 2 / 3))) return;
        LeftBehind.LOGGER.info("Steve has heard {} {} times now", disc, memory.observe(HEARD + disc));
        memory.setDirty();
    }
}
