package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.Remnant;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Mood;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SanityStage;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModEntities;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The authored half of the story. Steve's behaviour decides when things happen;
 * the director decides what is allowed to happen, and in which act.
 */
public final class StoryDirector {
    /** Ticks into a world before Steve first shows up (about 2 minutes). */
    private static final long FIRST_APPEARANCE = 2400;
    /** A daytime episode lasts about 3 minutes. A night episode lasts until sunrise. */
    private static final int DAY_EPISODE_LENGTH = 3600;
    /** If you kill him he's back the next morning. At least this long, and never longer than a day. */
    private static final long RETURN_SOONEST = 1200;
    private static final long RETURN_LATEST = 24000;

    private static @Nullable Herobrine activeHerobrine;
    private static @Nullable Remnant activeGhost;
    private static final Map<UUID, Long> NEXT_AMBIENT = new HashMap<>();
    private static boolean wasDark;
    private static boolean wasRaining;

    private StoryDirector() {}

    /** Forget everything that isn't saved with the world. Called when a server starts. */
    public static void resetTransient() {
        activeHerobrine = null;
        activeGhost = null;
        NEXT_AMBIENT.clear();
        Sense.clear();
        Score.resetTransient();
        Scenes.resetTransient();
        Caves.resetTransient();
        Stalker.resetTransient();
        Presence.resetTransient();
        Tunnels.resetTransient();
        HerobrineMind.resetTransient();
        Structures.resetTransient();
        Order.resetTransient();
        Omens.resetTransient();
        StoryLog.resetTransient();
        Haunt.resetTransient();
        Notice.resetTransient();
        Whereabouts.reset();
        dev.leftbehind.entity.Company.reset();
        steveMissingSince = -1;
        catchFrozenSince = -1;
        catchSeekSince = -1;
        catchStillSince = -1;
        catchLastPos = null;
        lastTogether = -1;
        belowSince = -1;
        calledAt = -1;
        calledBy = null;
        wasDark = false;
        wasRaining = false;
    }

    // ---- main loop ------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (level.players().isEmpty()) return;
        if (Show.playing() != null) return; // the story waits until he has finished showing off
        long time = level.getGameTime();
        if (time % 5 == 0) Sense.tick(server, time);
        SteveMemory memory = SteveMemory.get(server);
        // After Tomorrow (or One With Him) he is gone from this world: nothing haunts it any more.
        boolean peace = memory.flag("herobrine_gone");
        if (!peace) {
            Haunt.tick(server);
            Puzzles.tick(server);
        }
        if (time % 20 != 0) return;
        RandomSource random = level.getRandom();
        dev.leftbehind.entity.Company.second(level);
        if (!memory.flag("steve_gone")) Whereabouts.second(level, memory);
        // He's asleep in the World That Left Behind. Out here the story waits for him, and nobody else turns up.
        if (dev.leftbehind.dream.Crossing.steveAway(server)) return;

        OriginalSteve steve = findSteve(level);
        if (steve != null) {
            steveMissingSince = -1;
            steveLastBusy = steve.work().goals().trip() != null || steve.work().chores().build().building() || steve.atHome() || steve.isStaying();
        } else if (memory.steveId != null && steveMissingSince < 0) {
            steveMissingSince = time;
        }
        // Where he was has gone to sleep (you went far off). Busy with something of his own, he gets four minutes to
        // finish before he turns up next to you; otherwise a few seconds. Come back and he's still there.
        // Getting over a crossing, he stays where he went to sit until you come back to him (up to eight minutes).
        boolean withdrawnAway = dev.leftbehind.dream.Aftermath.withdrawn() && !memory.steveDead && !memory.flag("came_back");
        boolean steveWaiting = steve == null && memory.steveId != null && steveMissingSince >= 0
                && time - steveMissingSince < (withdrawnAway ? 20 * 60 * 8 : steveLastBusy ? 20 * 60 * 4 : 20 * 8);
        if (steve == null && memory.steveDead && !memory.flag("steve_gone") && backFromTheDead(level, memory, time)) {
            memory.steveDead = false;
            memory.sanity = Math.max(memory.sanity, 40f);
            memory.setFlag("came_back");
            memory.setDirty();
        }
        if (steve == null && !steveWaiting && !memory.steveDead && !memory.flag("steve_gone") && time > FIRST_APPEARANCE) {
            // If the chunk he was in has gone to sleep mid-episode, the episode is over.
            if (memory.mood().inEpisode()) memory.setMood(Mood.NORMAL);
            boolean returning = memory.flag("came_back") && memory.setFlag("came_back_said");
            steve = spawnSteveNear(level, memory, randomPlayer(level));
            // Nowhere for him to stand (you're at sea): the same words next time.
            if (steve == null && returning) memory.clearFlag("came_back_said");
            if (steve != null && returning) {
                SteveVoice.steve(steve, "...I came back. I always come back. That's the worst part.");
                memory.clearFlag("came_back");
                memory.clearFlag("came_back_said");
            }
        }
        if (steve == null) {
            // He's off finishing something where you can't see him: the world goes on haunting you without him.
            if (steveWaiting) {
                if (time % 100 == 0) Progress.checkActs(server, memory);
                Relics.second(level, memory);
                ambience(level, memory, time);
                if (!peace) {
                    Notice.second(level, memory, null);
                    Presence.second(level, memory, time);
                    Caves.second(level, memory, time);
                    Tunnels.second(level, memory, time);
                    Stalker.second(level, memory, time);
                    Structures.second(level, memory);
                    Order.second(level, memory, null);
                }
                Structures.serverTick(level);
            }
            return;
        }
        if (memory.counter("act") == 0) Progress.setAct(server, memory, 1, true);

        Mood mood = memory.mood();
        // He is always around. If everyone wanders off, he finds them again: see catchUp.
        double away = nearestPlayerHorizontalSqr(level, steve);
        if (mood == Mood.NORMAL) catchUp(level, steve, away, time);
        else {
            catchFrozenSince = -1;
            catchSeekSince = -1;
        }

        if (mood == Mood.FLEEING || mood == Mood.TRAUMA || mood == Mood.RAMPAGE) {
            long end = memory.counter("episode_end");
            long since = time - memory.counter("episode_start");
            boolean over = end > 0 ? time >= end : (level.isBrightOutside() && since > 600);
            if (over) steve.beginReturn(level, memory);
        }

        if (time % 100 == 0) Progress.checkActs(server, memory);
        Relics.second(level, memory);
        if (time % 1200 == 0) everyMinute(level, memory, steve);

        dayAndWeather(level, memory, steve);
        ambience(level, memory, time);
        Score.tick(level, memory, steve, time);
        if (!peace) {
            Notice.second(level, memory, steve);
            Presence.second(level, memory, time);
            Caves.second(level, memory, time);
            Tunnels.second(level, memory, time);
            Stalker.second(level, memory, time);
            Structures.second(level, memory);
            Order.second(level, memory, steve);
        }
        Structures.serverTick(level);

        if (mood.inEpisode()) return;
        if (memory.sanity <= 0f) {
            taken(level, memory, steve);
            return;
        }
        if (!peace) Scenes.consider(level, memory, steve);
        if (Scenes.busy()) return;
        Reactions.watchPlayers(level, steve, memory);
        Discs.second(level, steve, memory);
        steve.work().chores().together().hurry(level, memory);
        dev.leftbehind.today.Shaders.second(level, steve, memory);
        dev.leftbehind.today.Eyes.second(level, steve, memory);
        StoryLog.second(level, memory, steve);
        if (peace) return;
        Haunt.second(level, memory, steve);

        // Fraying: he starts seeing things.
        if (memory.sanityStage().atMost(SanityStage.FRAYING) && random.nextInt(memory.sanity < 25f ? 300 : 600) == 0) {
            if (memory.sanity < 25f) {
                // Breaking: someone else's words come out of his mouth, and he hears them a moment later.
                Reactions.story(steve, "unstable", 120, "He is mine. ...what? Did I say something?",
                        "Every version of him. ...sorry. I don't know where that came from.",
                        "It remembers because I let it. ...that isn't mine. That's not my sentence.",
                        "You are in the way. ...not you. I didn't mean you. I didn't mean anything.");
            } else {
                Reactions.story(steve, "unstable", 120, "Did you see that?", "He's here. He's always here.",
                        "Not now. I'm talking to them.", "He's standing behind the tree. ...no. Nothing. There's nothing there.",
                        "Stop whispering. I can hear you. Both of you.", "Count with me. One. Two. ...what comes after two?");
            }
        }

        // Somebody is at one of the places, and what happens there is happening: he doesn't walk into his own scene.
        if (Order.live(level)) return;
        int act = memory.act();
        boolean herobrineGone = activeHerobrine == null || activeHerobrine.gone();
        long today = level.getOverworldClockTime() / 24000L + 1;
        boolean seenToday = act < 3 && memory.counter("herobrine_day") == today; // before Act III, once a day at most
        // Act I: from the second day he is out there now and then, far off, once a day at most. He learns your places.
        if (act == 1 && herobrineGone && !seenToday && memory.flag("first_glimpse") && level.getOverworldClockTime() >= 24000L
                && time >= memory.counter("next_herobrine")) {
            memory.setCounter("next_herobrine", time + 2400 + random.nextInt(2400));
            float chance = level.isDarkOutside() ? 0.30f : 0.06f;
            ServerPlayer player = randomPlayer(level);
            if (player != null && random.nextFloat() < chance) {
                if (Stalker.known(memory, player.getUUID()) >= 4 && random.nextBoolean()) Stalker.waitAhead(level, player);
                else Stalker.glimpse(level, player);
            }
        }
        if (act >= 2 && herobrineGone && !seenToday && time >= memory.counter("next_herobrine")) {
            int interval = act == 2 ? 6000 : act == 3 ? 4200 : 3000;
            memory.setCounter("next_herobrine", time + interval + random.nextInt(interval));
            float chance = level.isDarkOutside() ? 0.55f : 0.14f;
            chance += Math.min(memory.breaches, 5) * 0.03f;
            if (random.nextFloat() < chance) {
                // The first three nights Steve loses have their place in the order. After those he just comes for him.
                boolean atSteve = act >= 3 && memory.breaches >= 3 && Order.free(level, memory) && random.nextInt(100) < 55;
                ServerPlayer player = randomPlayer(level);
                if (atSteve) spawnHerobrine(level, steve);
                // To you he only comes if he's interested, and the more he is the likelier it gets.
                else if (player != null && random.nextFloat() < visits(player) && (random.nextInt(100) >= 50 || Stalker.waitAhead(level, player) == null)) {
                    spawnHerobrineWatching(level, player);
                }
            }
        }

        boolean ghostGone = activeGhost == null || activeGhost.isRemoved();
        if (act >= 2 && ghostGone && time >= memory.counter("next_ghost")) {
            int interval = act >= 4 ? 2400 : 3600;
            memory.setCounter("next_ghost", time + interval + random.nextInt(interval));
            boolean rightTime = level.isDarkOutside() || level.isRaining() || random.nextInt(4) == 0;
            ServerPlayer player = randomPlayer(level);
            if (rightTime && player != null && (herobrineGone || random.nextBoolean())) {
                spawnGhost(level, player, (int) memory.counter("ghost_count") % 3);
            }
        }
    }

    /** Whoever killed him, he's back by the next morning. (He only really dies by your hand: see OriginalSteve.setHealth.) */
    private static boolean backFromTheDead(ServerLevel level, SteveMemory memory, long time) {
        long since = time - memory.counter("steve_died_at");
        boolean nextDay = level.getOverworldClockTime() / 24000L > memory.counter("steve_died_day");
        return since > RETURN_LATEST || since > RETURN_SOONEST && nextDay && level.isBrightOutside();
    }

    private static void everyMinute(ServerLevel level, SteveMemory memory, OriginalSteve steve) {
        if (memory.mood().inEpisode()) return;
        memory.addSanity(sanityDrift(level, memory, steve));
        for (Relationship r : memory.relationships.values()) {
            if (r.anger > 0) r.addAnger(-1f);
        }
        // Just being around him counts for something, up to a point.
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.distanceToSqr(steve) > 20 * 20) continue;
            Relationship r = memory.relationship(player.getUUID());
            if (!r.stage().atLeast(AngerStage.RESENTMENT) && r.trust < 50f) r.addTrust(0.6f);
            if (r.trust >= 60f) Progress.grant(player, "trusted");
        }
        memory.setDirty();
    }

    private static void dayAndWeather(ServerLevel level, SteveMemory memory, OriginalSteve steve) {
        boolean dark = level.isDarkOutside();
        boolean raining = level.isRaining();
        if (dark != wasDark) {
            wasDark = dark;
            if (!memory.mood().inEpisode() && nearestPlayerDistanceSqr(level, steve) < 24 * 24) {
                if (dark) {
                    // Nowhere to go for the night: he offers to build something. Otherwise, a word about the dark.
                    ServerPlayer homeless = null;
                    for (ServerPlayer p : level.players()) {
                        if (!p.isSpectator() && p.distanceToSqr(steve) < 24 * 24 && homeOf(p, level) == null && memory.trust(p.getUUID()) >= 10f) homeless = p;
                    }
                    boolean offered = false;
                    if (homeless != null && !steve.work().chores().build().building()) {
                        long before = memory.counter("cd_offer_shelter");
                        steve.work().chores().build().offerShelter(level, homeless);
                        offered = memory.counter("cd_offer_shelter") != before;
                    }
                    if (!offered) {
                        Reactions.remark(steve, "nightfall", 120, "It's getting dark. You should be inside.", "Night. I don't sleep. I just wait.",
                                "The first night is always the worst. You never forget your first night.");
                    }
                    if (memory.highestTrust() >= 25f) Journal.unlock(level.getServer(), "mem_first_night");
                } else {
                    Reactions.remark(steve, "sunrise", 120, "Morning. We made it.", "The sun came back. It doesn't always feel like it will.",
                            "Good morning.");
                }
            }
        }
        if (raining != wasRaining) {
            wasRaining = raining;
            if (raining && !memory.mood().inEpisode() && nearestPlayerDistanceSqr(level, steve) < 24 * 24) {
                Reactions.remark(steve, "rain", 300, "Rain. There didn't use to be rain.", "I like the sound. It covers the other sounds.");
            }
        }
    }

    /**
     * How his sanity moves on its own, per minute. Light, daylight and someone he trusts nearby bring it back.
     * The dark, and deep places, wear it down.
     */
    private static float sanityDrift(ServerLevel level, SteveMemory memory, OriginalSteve steve) {
        BlockPos at = steve.blockPosition();
        boolean sky = level.canSeeSky(at.above());
        int light = level.getMaxLocalRawBrightness(at);
        float drift;
        if (!sky && steve.getY() < 40) drift = light >= 10 ? 0.3f : -0.6f;   // deep down: torches help
        else if (level.isDarkOutside()) drift = light >= 8 ? 0.4f : -0.3f;   // night: only light helps
        else drift = 1.0f;                                                    // daylight
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.distanceToSqr(steve) < 12 * 12 && memory.trust(player.getUUID()) >= 50f) {
                drift += 0.5f;
                break;
            }
        }
        return drift;
    }

    // ---- ambience -------------------------------------------------------------------

    private static void ambience(ServerLevel level, SteveMemory memory, long time) {
        int act = memory.act();
        RandomSource random = level.getRandom();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            Long next = NEXT_AMBIENT.get(player.getUUID());
            if (next == null) {
                NEXT_AMBIENT.put(player.getUUID(), time + 600 + random.nextInt(600));
                continue;
            }
            if (time < next) continue;
            int gap = switch (act) {
                case 1 -> 2400;
                case 2 -> 1500;
                case 3 -> 1000;
                default -> 700;
            };
            NEXT_AMBIENT.put(player.getUUID(), time + gap + random.nextInt(gap));
            if (isHunted(player) || Order.live(level)) continue;
            boolean dark = level.isDarkOutside();
            boolean indoors = !level.canSeeSky(player.blockPosition().above());
            boolean underground = indoors && player.getY() < 55;
            int roll = random.nextInt(100);
            if (act == 1) {
                // Act I: nothing you could swear to. A tune a long way off, someone digging, a creak, a drip, steps.
                if (dark && !indoors && roll < 30) Fx.soundTo(player, Fx.behind(player, 26.0), ModSounds.TUNE_FAR, SoundSource.AMBIENT, 2.0f, 1.0f);
                else if (underground && roll < 40) Fx.soundTo(player, Fx.behind(player, 14.0), ModSounds.DIGGING_DOWN, SoundSource.AMBIENT, 0.8f, 1.0f);
                else if (underground && roll < 62) Fx.soundTo(player, Fx.behind(player, 14.0), ModSounds.FAR_MINING, SoundSource.AMBIENT, 0.6f, 1.0f);
                else if (underground && roll < 80) Fx.soundTo(player, Fx.behind(player, 5.0), ModSounds.DRIP, SoundSource.AMBIENT, 0.7f, 1.0f);
                else if (indoors && !underground && roll < 55) Fx.soundTo(player, Fx.behind(player, 3.0), ModSounds.CREAK, SoundSource.AMBIENT, 0.7f, 1.0f);
                else if (dark && roll < 70) Fx.soundTo(player, Fx.behind(player, 16.0), ModSounds.FAR_STEPS, SoundSource.AMBIENT, 0.45f, 1.0f);
                else if (!indoors && roll < 78) Fx.soundTo(player, Fx.behind(player, 20.0), ModSounds.DOOR_FAR, SoundSource.AMBIENT, 0.4f, 1.0f);
                continue;
            }
            if (!dark && !indoors && roll < 55) continue; // Daylight in the open is mostly safe. Mostly.
            if (roll < 22) {
                // His things, not a horror-film drone: the world's own hum underground, Steve's tune played wrong
                // out in the dark, and indoors, something counting on stone.
                if (underground) Fx.soundTo(player, ModSounds.SEED, SoundSource.AMBIENT, 0.55f, 1.0f);
                else if (!indoors) Fx.soundTo(player, Fx.behind(player, 22.0), ModSounds.TUNE_WRONG, SoundSource.AMBIENT, 1.8f, 1.0f);
                else Fx.soundTo(player, Fx.behind(player, 6.0), ModSounds.COUNT, SoundSource.AMBIENT, 0.9f, 1.0f);
            } else if (roll < 36 && !indoors) {
                // Someone is building something, out of sight. You will find out what later.
                Fx.soundTo(player, Fx.behind(player, 30.0), ModSounds.BUILDING_FAR, SoundSource.AMBIENT, 2.2f, 0.95f + random.nextFloat() * 0.1f);
            } else if (roll < 50 && indoors) {
                // Something knocks, behind you, on something that might be your door.
                Fx.soundTo(player, Fx.behind(player, 5.0), ModSounds.KNOCK, SoundSource.AMBIENT, 1.0f, 0.9f + random.nextFloat() * 0.2f);
            } else if (roll < 60) {
                if (underground && random.nextBoolean()) Fx.soundTo(player, Fx.behind(player, 12.0), ModSounds.FAR_MINING, SoundSource.AMBIENT, 0.7f, 0.9f);
                else if (indoors && random.nextBoolean()) Fx.soundTo(player, Fx.behind(player, 3.0), ModSounds.CREAK, SoundSource.AMBIENT, 0.8f, 0.9f);
                else Fx.soundTo(player, Fx.behind(player, 10.0), ModSounds.DIGGING_DOWN, SoundSource.AMBIENT, 0.9f, 0.9f);
            } else if (roll < 72 && (act >= 3 || (act == 2 && dark && roll >= 66))) {
                // Words, close behind you. Real ones now: "turn around", "i'm right behind you".
                if (act >= 3 && random.nextInt(3) == 0) Herobrine.whisper(player, HerobrineMind.whisperFor(level, player));
                else Fx.soundTo(player, Fx.behind(player, 2.5), ModSounds.WHISPER, SoundSource.AMBIENT, act == 2 ? 0.6f : 0.8f, 1.0f);
            } else if (roll < 82 && act >= 3) {
                // Steve's tune, hummed right behind you. Steve isn't humming.
                if (random.nextBoolean()) Fx.soundTo(player, Fx.behind(player, 2.0), ModSounds.HUM, SoundSource.AMBIENT, 0.7f, 1.0f);
                else Fx.soundTo(player, Fx.behind(player, 1.5), ModSounds.BREATH, SoundSource.AMBIENT, 0.8f, 1.0f);
            } else if (roll < 90 && act >= 3 && memory.sanity < 70f) {
                Fx.soundTo(player, ModSounds.STATIC, SoundSource.AMBIENT, 0.5f, 1.0f);
                Fx.staticFlash(player, 6);
            } else if (roll < 94 && act >= 3 && dark) {
                // For three frames, in the dark, something looks back.
                Fx.eyes(player, 3);
            } else if (roll < 97 && act >= 4) {
                Fx.soundTo(player, ModSounds.WINDING_DOWN, SoundSource.AMBIENT, 0.6f, 1.0f);
            } else if (roll < 100 && act >= 2) {
                Fx.soundTo(player, Fx.behind(player, 4.0), ModSounds.STALK_STEP, SoundSource.HOSTILE, 0.6f, 1.0f);
            }
        }
    }

    // ---- settings -------------------------------------------------------------------

    public static boolean griefingAllowed(ServerLevel level) {
        return level.getGameRules().get(GameRules.MOB_GRIEFING) && !SteveMemory.get(level.getServer()).flag("set_no_grief");
    }

    public static boolean huntAllowed(ServerLevel level) {
        return !SteveMemory.get(level.getServer()).flag("set_no_hunt");
    }

    // ---- Steve presence ---------------------------------------------------------

    public static @Nullable OriginalSteve findSteve(ServerLevel level) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        if (memory.steveId == null) return null;
        Entity entity = level.getEntity(memory.steveId);
        return entity instanceof OriginalSteve steve && steve.isAlive() ? steve : null;
    }

    public static @Nullable OriginalSteve spawnSteveNear(ServerLevel level, SteveMemory memory, @Nullable ServerPlayer player) {
        if (player == null) return null;
        // Where you really are: in the mine with you, not up on the grass above it.
        BlockPos spot = dev.leftbehind.entity.Arrival.near(level, player, 12, 24);
        return spot != null ? spawnSteveAt(level, memory, spot, null) : spawnSteveAt(level, memory, player.blockPosition(), 16, 28);
    }

    public static @Nullable OriginalSteve spawnSteveAt(ServerLevel level, SteveMemory memory, BlockPos center, int min, int max) {
        return spawnSteveAt(level, memory, center, new int[]{min, max});
    }

    /** At exactly this spot (ring null), or on the surface in a ring around it. */
    private static @Nullable OriginalSteve spawnSteveAt(ServerLevel level, SteveMemory memory, BlockPos center, int @Nullable [] ring) {
        OriginalSteve steve = ModEntities.ORIGINAL_STEVE.create(level, EntitySpawnReason.EVENT);
        if (steve == null) return null;
        if (ring == null) steve.snapTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        else if (!moveNear(level, steve, center, ring[0], ring[1])) return null;
        level.addFreshEntity(steve);
        boolean firstTime = memory.steveId == null;
        // Not the first time: he's the same Steve, with the same things in his pockets.
        if (!firstTime && !memory.belongings.isEmpty()) {
            steve.work().restore(memory.belongings);
            LeftBehind.LOGGER.info("Steve found you again ({} things with him).", memory.belongings.size());
        }
        memory.steveId = steve.getUUID();
        memory.setDirty();
        if (firstTime) LeftBehind.LOGGER.info("Original Steve has arrived.");
        return steve;
    }

    /** Places an entity on the surface somewhere in a ring around a point. */
    public static boolean moveNear(ServerLevel level, Entity entity, BlockPos center, int minDist, int maxDist) {
        BlockPos pos = surfaceNear(level, center, minDist, maxDist);
        if (pos == null) return false;
        entity.stopRiding();
        entity.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        return true;
    }

    /** A dry place to stand on the surface, somewhere in a ring around a point. */
    public static @Nullable BlockPos surfaceNear(ServerLevel level, BlockPos center, int minDist, int maxDist) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            int dist = minDist + random.nextInt(Math.max(1, maxDist - minDist));
            int x = center.getX() + (int) (Math.cos(angle) * dist);
            int z = center.getZ() + (int) (Math.sin(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockState below = level.getBlockState(new BlockPos(x, y - 1, z));
            // The top of a trunk doesn't count: that's inside the leaves.
            if (below.getFluidState().isEmpty() && !below.isAir() && !below.is(net.minecraft.tags.BlockTags.LOGS)) return new BlockPos(x, y, z);
        }
        return null;
    }

    /** When he was last nowhere to be found (his chunk unloaded), and whether he was busy with his own things then. */
    private static long steveMissingSince = -1;
    private static boolean steveLastBusy;

    /** When his spot stopped ticking, when he set off to find you, and where he was a while ago (-1 / null: not now). */
    private static long catchFrozenSince = -1;
    private static long catchSeekSince = -1;
    private static long catchStillSince = -1;
    private static @Nullable Vec3 catchLastPos;

    /** When you were last together, since when you've been on different levels (you in a mine, him on the grass). */
    private static long lastTogether = -1;
    private static long belowSince = -1;
    /** Somebody called him ("Steve, come here"): who, and when. */
    private static long calledAt = -1;
    private static @Nullable UUID calledBy;

    /** You called and he heard: he drops his own things and comes, and he's with you in under half a minute. */
    static void callSteve(ServerPlayer player, OriginalSteve steve) {
        steve.orderNothing();
        steve.stopGoingHome();
        steve.work().goals().abort();
        steve.work().cancel();
        steve.seek(player);
        calledAt = steve.level().getGameTime();
        calledBy = player.getUUID();
    }

    /** You called and his spot isn't even loaded: he stops waiting and turns up. */
    static void hurryBack() {
        steveMissingSince = -100000;
    }

    /**
     * Keeping up with you, so that he's never just gone. What he does on his own always ends with him back at your side:
     * <ul>
     * <li>Busy with something of his own (a mining trip, a build, a night at home, staying where you told him), he may be
     * up to 200 blocks away. Otherwise 80.</li>
     * <li>Past that, or when you've gone down into the ground without him, he walks after you. If he's still nowhere near
     * after a while he turns up close by, out of your sight, on ground you could walk to from where you are.</li>
     * <li>You called him: he comes now.</li>
     * <li>Whatever his own idea was, after five minutes without seeing you he leaves it and comes.</li>
     * <li>His place has gone to sleep (a low simulation distance), or he's stuck: the same, after a short wait.</li>
     * <li>You're on the other side of the world (a teleport, a portal): he comes straight away.</li>
     * </ul>
     * The exceptions are the ones you're told about: he ran (an episode), he wants to be alone (after a crossing), or he's hurt.
     */
    private static void catchUp(ServerLevel level, OriginalSteve steve, double away, long time) {
        // Getting over a crossing, he stays where he went to sit. He doesn't come looking for you. Hurt, he can't.
        if (steve.down() || dev.leftbehind.dream.Aftermath.withdrawn() && away < 400 * 400) {
            if (catchSeekSince >= 0) steve.seek(null);
            catchSeekSince = -1;
            catchFrozenSince = -1;
            catchStillSince = time;
            catchLastPos = steve.position();
            lastTogether = time;
            belowSince = -1;
            calledAt = -1;
            return;
        }
        ServerPlayer caller = calledBy == null ? null : level.getServer().getPlayerList().getPlayer(calledBy);
        boolean called = calledAt >= 0 && caller != null && caller.level() == level && !caller.isSpectator();
        ServerPlayer player = called ? caller : nearestPlayer(level, steve);
        if (player == null) return;
        double apart = player.distanceTo(steve);
        if (called && (apart < 10 && steve.hasLineOfSight(player) || time - calledAt > 20 * 60)) {
            called = false;
            calledAt = -1;
            calledBy = null;
        }
        boolean ticking = level.isPositionEntityTicking(steve.blockPosition());
        var work = steve.work();
        boolean trip = work.goals().trip() != null;
        boolean asked = trip && work.goals().trip().wasAsked() || work.request() != null;
        boolean busy = !called && (trip || work.chores().build().building() || steve.atHome() || steve.isStaying());
        if (ticking) catchFrozenSince = -1;
        else if (catchFrozenSince < 0) catchFrozenSince = time;
        Vec3 pos = steve.position();
        if (catchLastPos == null || catchLastPos.distanceToSqr(pos) > 3 * 3) {
            catchLastPos = pos;
            catchStillSince = time;
        }
        if (lastTogether < 0 || apart < 24 || apart < 48 && steve.hasLineOfSight(player)) lastTogether = time;
        // On different levels: straight above you isn't "with you".
        boolean levels = Math.abs(player.getY() - steve.getY()) > 14 && apart > 20 && !player.isFallFlying() && !player.getAbilities().flying;
        if (busy || !levels) belowSince = -1;
        else if (belowSince < 0) belowSince = time;

        double far = busy ? 200 : 80;
        boolean go = false;
        String why = null;
        int patience = 20 * 60;
        if (away > 400 * 400) {
            why = "far away";
        } else if (!ticking) {
            if (away > 40 * 40 && time - catchFrozenSince > (called ? 20 * 3 : busy ? 20 * 60 * 4 : 20 * 10)) why = "asleep out there";
        } else if (called) {
            go = apart > 8;
            patience = 20 * 22;
        } else if (away > far * far) {
            go = true;
        } else if (belowSince >= 0 && time - belowSince > 20 * 12) {
            go = true;
            patience = 20 * 30;
        } else if (busy && !asked && !steve.atHome() && !steve.isStaying() && time - lastTogether > 20 * 60 * 5) {
            go = true;
        } else if (!busy && away > 24 * 24 && time - catchStillSince > 20 * 60 && steve.tryingToFollow() && steve.getTarget() == null) {
            why = "stuck";
        }
        if (go) {
            if (catchSeekSince < 0) {
                catchSeekSince = time;
                if (!called) {
                    work.goals().abort();
                    work.cancel();
                }
                LeftBehind.LOGGER.info("Steve sets off to find the players ({} blocks away, {} apart{})", Math.round(Math.sqrt(away)), Math.round(apart),
                        called ? ", called" : "");
            }
            // "Stay here" ends when you've gone this far.
            steve.stopStaying();
            steve.seek(player);
            if (time - catchSeekSince > patience) why = called ? "you called" : "couldn't find the way";
        } else if (why == null) {
            if (catchSeekSince >= 0) steve.seek(null);
            catchSeekSince = -1;
        }
        if (why == null) return;
        // Nowhere to stand near you right now (you're at sea, or flying): he tries again next second.
        boolean there = dev.leftbehind.entity.Arrival.put(level, steve, player, called ? 6 : 12, 24)
                || !dev.leftbehind.entity.Company.underground(player) && moveNear(level, steve, player.blockPosition(), 8, 30);
        if (!there) return;
        LeftBehind.LOGGER.info("Steve catches up with the players ({}, he was {} blocks away)", why, Math.round(apart));
        catchFrozenSince = -1;
        catchSeekSince = -1;
        catchStillSince = time;
        belowSince = -1;
        lastTogether = time;
        catchLastPos = steve.position();
        steve.getNavigation().stop();
        steve.moves().reset();
        steve.stopGoingHome();
        steve.stopStaying();
        work.goals().abort();
        work.cancel();
        // The last few steps he walks, so you see him come.
        steve.seek(player);
    }

    private static @Nullable ServerPlayer nearestPlayer(ServerLevel level, Entity entity) {
        ServerPlayer best = null;
        double bestD = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            double dx = p.getX() - entity.getX();
            double dz = p.getZ() - entity.getZ();
            if (dx * dx + dz * dz < bestD) {
                bestD = dx * dx + dz * dz;
                best = p;
            }
        }
        return best;
    }

    private static double nearestPlayerHorizontalSqr(ServerLevel level, Entity entity) {
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - entity.getX();
            double dz = p.getZ() - entity.getZ();
            best = Math.min(best, dx * dx + dz * dz);
        }
        return best;
    }

    private static double nearestPlayerDistanceSqr(ServerLevel level, Entity entity) {
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) best = Math.min(best, p.distanceToSqr(entity));
        return best;
    }

    public static @Nullable ServerPlayer randomPlayer(ServerLevel level) {
        List<ServerPlayer> players = new ArrayList<>(level.players());
        players.removeIf(ServerPlayer::isSpectator);
        return players.isEmpty() ? null : players.get(level.getRandom().nextInt(players.size()));
    }

    /** A player's home: their bed or respawn anchor in the overworld, if they have one. */
    public static @Nullable BlockPos homeOf(ServerPlayer player, ServerLevel level) {
        ServerPlayer.RespawnConfig config = player.getRespawnConfig();
        if (config == null || !config.respawnData().globalPos().dimension().equals(Level.OVERWORLD)) return null;
        return config.respawnData().pos();
    }

    public static @Nullable ServerPlayer mostTrusted(ServerLevel level, SteveMemory memory) {
        ServerPlayer best = null;
        float bestTrust = -1;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            float trust = memory.trust(player.getUUID());
            if (trust > bestTrust) {
                bestTrust = trust;
                best = player;
            }
        }
        return best;
    }

    // ---- Herobrine ---------------------------------------------------------------

    /** He is busy with a show: no second one comes in the meantime, and the story doesn't count it as a visit. */
    static void lend(Herobrine acting) {
        activeHerobrine = acting;
    }

    static void giveBack(@Nullable Herobrine acting) {
        if (activeHerobrine == acting) activeHerobrine = null;
    }

    public static void clearActiveHerobrine() {
        activeHerobrine = null;
    }

    public static @Nullable Herobrine activeHerobrine() {
        return activeHerobrine == null || activeHerobrine.gone() ? null : activeHerobrine;
    }

    public static boolean isHunted(ServerPlayer player) {
        Herobrine h = activeHerobrine();
        return h != null && h.mode() == Herobrine.Mode.HUNT && player.getUUID().equals(h.targetId());
    }

    private static float visits(ServerPlayer player) {
        return switch (Notice.level(player)) {
            case NONE -> 0f;
            case LISTENING -> 0.5f;
            default -> 1f;
        };
    }

    /** He is near you now, wherever there's room for him to stand. {@link Notice} decides what he does next. */
    static @Nullable Herobrine herobrineNear(ServerLevel level, ServerPlayer player, int min, int max) {
        Herobrine herobrine = placeHerobrine(level, player, min, max);
        if (herobrine != null) return herobrine;
        // Underground there may be nowhere that far off: as near as there's a gap, then.
        return placeHerobrine(level, player, 3, 14);
    }

    private static @Nullable Herobrine placeHerobrine(ServerLevel level, Entity watched, int min, int max) {
        if (activeHerobrine != null && !activeHerobrine.isRemoved()) activeHerobrine.discard();
        Herobrine herobrine = ModEntities.HEROBRINE.create(level, EntitySpawnReason.EVENT);
        if (herobrine == null) return null;
        boolean placed = false;
        for (int attempt = 0; attempt < 12; attempt++) {
            if (!moveNear(level, herobrine, watched.blockPosition(), min, max)) continue;
            placed = true;
            if (watched instanceof net.minecraft.world.entity.LivingEntity living && living.hasLineOfSight(herobrine)) break;
        }
        if (!placed) return null;
        herobrine.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, watched.getEyePosition());
        level.addFreshEntity(herobrine);
        adopt(herobrine);
        return herobrine;
    }

    /** Makes a Herobrine placed somewhere else (a scene) the one the rest of the story knows about. */
    public static void adopt(Herobrine herobrine) {
        activeHerobrine = herobrine;
        SteveMemory memory = SteveMemory.get(herobrine.level().getServer());
        memory.setCounter("herobrine_day", herobrine.level().getOverworldClockTime() / 24000L + 1);
        memory.setDirty();
    }

    /**
     * Sanity reaches nothing. For a while, he isn't the one behind his eyes. He doesn't know anyone, and he runs,
     * and if it's dark the night is lost. He comes back with a little of himself, not all of it.
     */
    private static void taken(ServerLevel level, SteveMemory memory, OriginalSteve steve) {
        memory.sanity = 12f;
        memory.addCounter("taken", 1);
        memory.setDirty();
        SteveVoice.steve(steve, level.getRandom(), "...who are you? Where is he? Where did he go?", "I don't know you. Stay back. I don't KNOW you.");
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(steve) < 48 * 48) {
                Fx.staticFlash(player, 16);
                Fx.shake(player, 20);
            }
        }
        if (memory.setFlag("taken_seen")) Journal.unlock(level.getServer(), "note_taken");
        steve.orderNothing();
        steve.beginFlee(level, memory, 900);
        LeftBehind.LOGGER.info("Steve was taken (sanity 0)");
    }

    /** He stands where Steve will see him. */
    public static @Nullable Herobrine spawnHerobrine(ServerLevel level, OriginalSteve steve) {
        Herobrine herobrine = placeHerobrine(level, steve, 14, 30);
        if (herobrine != null) herobrine.watchSteve(900);
        return herobrine;
    }

    /** He stands a long way off and watches a player. */
    public static @Nullable Herobrine spawnHerobrineWatching(ServerLevel level, ServerPlayer player) {
        Herobrine herobrine = placeHerobrine(level, player, 28, 44);
        if (herobrine != null) herobrine.watchPlayer(player, 700 + level.getRandom().nextInt(500), true);
        return herobrine;
    }

    /** He stands at one spot (where the quiet came from) and watches a player. */
    public static @Nullable Herobrine spawnHerobrineWatchingAt(ServerLevel level, ServerPlayer player, BlockPos at) {
        if (activeHerobrine != null && !activeHerobrine.isRemoved()) activeHerobrine.discard();
        Herobrine herobrine = ModEntities.HEROBRINE.create(level, EntitySpawnReason.EVENT);
        if (herobrine == null) return null;
        BlockPos ground = surfaceNear(level, at, 0, 4);
        if (ground == null) return spawnHerobrineWatching(level, player);
        herobrine.snapTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, 0, 0);
        herobrine.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        level.addFreshEntity(herobrine);
        adopt(herobrine);
        herobrine.watchPlayer(player, 700 + level.getRandom().nextInt(500), true);
        return herobrine;
    }

    /** Testing: he appears close by and comes straight for the player. */
    public static @Nullable Herobrine spawnHunt(ServerLevel level, ServerPlayer player) {
        Herobrine herobrine = placeHerobrine(level, player, 14, 20);
        if (herobrine != null) herobrine.startHunt(level, player);
        return herobrine;
    }

    /**
     * Eye contact. Steve recognises someone he hoped never to see again.
     * He doesn't vanish. He runs, as far as he can get, and what happens next can be seen by anyone who follows.
     */
    public static void memoryBreach(ServerLevel level, OriginalSteve steve, @Nullable Herobrine herobrine) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        long time = level.getGameTime();
        memory.breaches++;
        memory.addSanity(-25f);
        memory.nightLog.clear();
        memory.setCounter("episode_start", time);
        memory.setCounter("episode_end", level.isDarkOutside() ? 0L : time + DAY_EPISODE_LENGTH);
        memory.setDirty();

        SteveVoice.steve(steve, level.getRandom(), "...no.", "You.", "I know you. Why do I know you?", "Not again. Please, not again.");
        Fx.sound(steve, ModSounds.BREACH, SoundSource.NEUTRAL, 1.6f, 1.0f);
        Fx.memoryDust(steve, 30);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(steve) < 64 * 64) {
                player.sendSystemMessage(Component.literal("Steve remembers.").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
                Fx.staticFlash(player, 10);
                Fx.shake(player, 30);
                Progress.grant(player, "breach");
            }
        }
        if (memory.setFlag("breach_seen")) Journal.unlock(level.getServer(), "note_breach");
        StoryLog.beat(level.getServer(), null, "breach");
        steve.orderNothing();
        steve.beginFlee(level, memory, 700);
        LeftBehind.LOGGER.info("Memory breach #{} (stability now {})", memory.breaches, memory.sanity);
    }

    // ---- ghosts ------------------------------------------------------------------

    public static @Nullable Remnant spawnGhost(ServerLevel level, ServerPlayer player, int variant) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        Remnant ghost = ModEntities.REMNANT.create(level, EntitySpawnReason.EVENT);
        if (ghost == null) return null;
        boolean placed = false;
        for (int attempt = 0; attempt < 10; attempt++) {
            if (!moveNear(level, ghost, player.blockPosition(), 20, 34)) continue;
            placed = true;
            if (player.hasLineOfSight(ghost)) break;
        }
        if (!placed) return null;
        ghost.setVariant(variant);
        ghost.setLifetime(700 + level.getRandom().nextInt(500));
        // Some of them are carrying something that somebody wrote down.
        for (String page : new String[]{"page_1", "page_2", "page_3", "page_6"}) {
            if (!memory.journal.contains(page)) {
                if (level.getRandom().nextInt(100) < 60) ghost.setPage(page);
                break;
            }
        }
        level.addFreshEntity(ghost);
        activeGhost = ghost;
        memory.addCounter("ghost_count", 1);
        return ghost;
    }

    public static void onGhostSeen(ServerLevel level, Remnant ghost, ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        if (memory.setFlag("ghost_seen")) Journal.unlock(level.getServer(), "note_ghosts");
        StoryLog.beat(level.getServer(), player, "ghost");
        memory.setFlag("seen_" + ghost.getVariant());
        Progress.grant(player, "ghost");
        OriginalSteve steve = findSteve(level);
        if (steve == null || steve.inEpisode() || steve.distanceToSqr(ghost) > 40 * 40) return;
        steve.getLookControl().setLookAt(ghost, 30f, 30f);
        memory.addSanity(-3f);
        String name = Remnant.NAMES[ghost.getVariant()];
        if (memory.setFlag("steve_saw_ghost")) {
            SteveVoice.steve(steve, "...I know them. I know them. They used to be here.");
            Journal.unlock(level.getServer(), "mem_others");
        } else {
            Reactions.story(steve, "ghost", 30, name + ". That's " + name + ". Don't go near, they don't like that.",
                    "They still don't walk. Nobody ever taught them how.", "Do they see us? I never know if they see us.");
        }
    }

    // ---- smashing ----------------------------------------------------------------

    public static @Nullable String describeSmash(BlockState state) {
        if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH) || state.is(BlockTags.LANTERNS)) return "put out a light";
        if (state.is(BlockTags.DOORS)) return "broke a door";
        if (state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE)) return "broke a window";
        if (state.is(BlockTags.CROPS)) return "tore up crops";
        if (state.is(BlockTags.FLOWER_POTS)) return "smashed a flower pot";
        return null;
    }

    public static @Nullable BlockPos findSmashable(ServerLevel level, BlockPos center, RandomSource random) {
        for (int attempt = 0; attempt < 60; attempt++) {
            BlockPos pos = center.offset(random.nextInt(21) - 10, random.nextInt(7) - 3, random.nextInt(21) - 10);
            if (describeSmash(level.getBlockState(pos)) != null) return pos;
        }
        return null;
    }

    // ---- anger ---------------------------------------------------------------------

    /** One deliberate act against a player's home, by anger stage. Returns what he did, or null. */
    public static @Nullable String provoke(ServerLevel level, OriginalSteve steve, ServerPlayer victim, BlockPos home, AngerStage stage) {
        RandomSource random = level.getRandom();
        if (stage.atLeast(AngerStage.ESCALATION) && level.getBlockState(home).is(BlockTags.BEDS)) {
            level.destroyBlock(home, false, steve);
            SteveVoice.steve(steve, "You don't live here anymore.");
            return "took your bed";
        }
        if (stage.atLeast(AngerStage.TERRITORIAL)) {
            SteveVoice.steve(steve, random, "This is my house.", "I was here first. I'm always here first.");
            return "claimed your house";
        }
        for (int attempt = 0; attempt < 40; attempt++) {
            BlockPos pos = home.offset(random.nextInt(17) - 8, random.nextInt(5) - 2, random.nextInt(17) - 8);
            BlockState state = level.getBlockState(pos);
            if ((state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH))) {
                level.destroyBlock(pos, false, steve);
                return "took a torch";
            }
            if (stage.atLeast(AngerStage.RETALIATION) && (state.is(BlockTags.DOORS) || state.is(Blocks.GLASS_PANE) || state.is(Blocks.GLASS))) {
                level.destroyBlock(pos, false, steve);
                return "broke your door";
            }
        }
        return null;
    }

    public static void onSteveDeath(ServerLevel level, OriginalSteve steve, DamageSource source) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        memory.setCounter("steve_died_at", level.getGameTime());
        memory.setCounter("steve_died_day", level.getOverworldClockTime() / 24000L);
        if (source.getEntity() instanceof ServerPlayer killer) {
            Relationship r = memory.relationship(killer.getUUID());
            r.addTrust(-40f);
            r.addAnger(30f);
            LeftBehind.LOGGER.info("Original Steve was killed by {}.", killer.getName().getString());
        }
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("It gets very quiet. Steve will be back in the morning.").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
        }
        if (activeHerobrine != null && !activeHerobrine.gone() && activeHerobrine.mode() != Herobrine.Mode.HUNT) {
            activeHerobrine.vanish(level, false);
        }
    }
}
