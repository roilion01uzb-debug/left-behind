package dev.leftbehind.story;

import dev.leftbehind.entity.Company;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What Herobrine says to you, from what he knows about you. He has been watching: where you sleep, where you dig,
 * what you carry, how much Steve trusts you, where you keep going back to. He picks the thing that will land.
 *
 * <p>Every line here is lower case and recorded in his voice.
 */
public final class HerobrineMind {
    private HerobrineMind() {}

    /** What each player heard lately, so he doesn't repeat himself. */
    private static final Map<UUID, Deque<String>> SAID = new HashMap<>();
    private static final int REMEMBERED = 40;

    public static void resetTransient() {
        SAID.clear();
    }

    /** One of these he hasn't said to them lately. */
    public static String pick(ServerPlayer player, List<String> pool) {
        Deque<String> said = SAID.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
        List<String> fresh = new ArrayList<>(pool);
        fresh.removeAll(said);
        List<String> from = fresh.isEmpty() ? pool : fresh;
        String line = from.get(player.getRandom().nextInt(from.size()));
        said.addLast(line);
        while (said.size() > REMEMBERED) said.removeFirst();
        return line;
    }

    public static String pick(ServerPlayer player, String... lines) {
        return pick(player, List.of(lines));
    }

    /** A whisper for this player, right now. */
    public static String whisperFor(ServerLevel level, ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        List<String> pool = new ArrayList<>();
        // What you're in the middle of lands hardest, so half the time it's that and nothing else.
        now(pool, level, player, memory);
        if (!pool.isEmpty() && player.getRandom().nextBoolean()) return pick(player, pool);
        around(pool, level, player, memory);
        between(pool, level, player, memory);
        whatHeIs(pool, level, memory);
        add(pool, "you are not the first one he followed", "it remembers because i let it", "i was here first",
                "you checked behind you. good. check again", "i do not blink. you do. that is how i move",
                "they keep writing that they removed me. ask yourself why they keep writing it",
                "you have not seen me for a while. that was not luck");
        return pick(player, pool);
    }

    /** What you're doing and holding, and the state you're in. */
    private static void now(List<String> pool, ServerLevel level, ServerPlayer player, SteveMemory memory) {
        ItemStack held = player.getMainHandItem();
        switch (Company.doing(player)) {
            case CHOP -> add(pool, "that tree was older than you", "cut them all down. then there is nowhere to hide", "i liked that one");
            case MINE -> add(pool, "keep digging. go on", "you woke something up. it was me", "every block you take, i count");
            case BUILD -> add(pool, "build it higher. i like to look down", "you put them up. i take them away", "put a door in it. i like doors");
            case FARM -> add(pool, "things grow where you bury them", "you will not be here for the harvest");
            case FIGHT -> add(pool, "they are not afraid of you. they are running from me", "one more. then it is quiet again");
            case TRAVEL -> add(pool, "you are going the wrong way", "i am already there", "walk faster");
            default -> {
                if (Company.settledFor(player) > 20 * 180) add(pool, "you have not moved in a while. neither have i", "stay right there");
            }
        }
        if (held.is(ItemTags.SWORDS)) add(pool, "a sword. how sweet of you", "swing it. see what happens");
        else if (held.is(Items.TORCH)) add(pool, "you think the light is for you", "every light you make shows me where you are");
        else if (held.is(Items.COMPASS)) add(pool, "it always points to where i started");
        else if (held.is(Items.FILLED_MAP) || held.is(Items.MAP)) add(pool, "the map is wrong now", "i am the part you have not drawn");
        else if (held.is(Items.CLOCK)) add(pool, "it does not matter what time it is");
        else if (held.is(Items.BOW) || held.is(Items.CROSSBOW)) add(pool, "arrows. i remember arrows");
        else if (held.is(ItemTags.BEDS)) add(pool, "put it anywhere. i will find it");
        else if (held.is(Items.DIAMOND)) add(pool, "all that digging, for something blue");
        else if (held.isEmpty()) add(pool, "empty hands");
        if (player.getOffhandItem().is(Items.SHIELD)) add(pool, "lower the shield. you cannot see me over it");
        if (player.getHealth() < 8f) add(pool, "you are bleeding", "lie down. it is easier", "you left a trail. it is red", "one more hit. i counted");
        if (player.getFoodData().getFoodLevel() <= 6) add(pool, "you are hungry. i do not get hungry");
        if (player.isInWater()) add(pool, "something touched your foot", "it is deep here. i walked across the bottom");
        if (player.isShiftKeyDown()) add(pool, "crouch lower. i can still see you");
    }

    /** Where you are and when. */
    private static void around(List<String> pool, ServerLevel level, ServerPlayer player, SteveMemory memory) {
        BlockPos home = StoryDirector.homeOf(player, level);
        if (home != null) {
            if (player.blockPosition().distSqr(home) < 24 * 24) {
                add(pool, "this is a small house", "i have been inside", "you sleep on the left side", "your door does not keep anything out",
                        "i stood next to your bed. you were dreaming", "one of these walls is hollow", "count your doors",
                        "someone moved your things. it was me");
            } else {
                add(pool, "your house is empty right now", "i know where you sleep", "go home. i will be there",
                        "there is a light on in your house. you turned it off", "your chests are open");
            }
        } else {
            add(pool, "you have nowhere to go back to", "no bed. no door. good");
        }
        if (Caves.underground(level, player)) add(pool, BELOW);
        if (player.getY() < 0) add(pool, "you are lower than the dead now", "the stone gets older here. so do i");
        if (level.isDarkOutside()) {
            add(pool, "you should be inside", "the night belongs to me", "your torches will not last", "morning is far away",
                    "you feel me before you see me. trust that");
        } else if (!Caves.underground(level, player)) {
            add(pool, "it is daytime. you thought that meant something", "the sun does not stop me");
        }
        if (level.isThundering()) add(pool, "that one was not mine. the next one is");
        else if (level.isRaining()) add(pool, "the rain covers my footsteps", "you cannot hear me in this. can you");
        if (level.getBiome(player.blockPosition()).is(BiomeTags.IS_FOREST) && player.getY() > 50) {
            add(pool, "one of these trees is not a tree", "there are more trees than yesterday", "the leaves are gone where i sleep");
        }
        if (Stalker.known(memory, player.getUUID()) >= 6) {
            add(pool, "i know all of your places", "you always walk the same way", "i learned you", "you come back to the same places",
                    "you look back less than you used to", "you stop at the same corner every time");
        }
    }

    /** You, him and Steve, and what has happened. */
    private static void between(List<String> pool, ServerLevel level, ServerPlayer player, SteveMemory memory) {
        OriginalSteve steve = StoryDirector.findSteve(level);
        float trust = memory.trust(player.getUUID());
        if (steve == null) {
            add(pool, "he is not coming");
        } else if (steve.down()) {
            add(pool, "he is on the ground. he is waiting for you. so am i");
        } else if (!steve.inEpisode()) {
            if (trust >= 50f) add(pool, "he trusts you. that is a mistake", "he talks about you", "you cannot keep him", "he said the same things to someone else");
            else if (trust < 15f) add(pool, "he does not like you either", "even he wants you gone");
            else add(pool, "he does not remember you. he will not remember you", "ask him what he did", "he calls everyone his friend. ask him how many");
            if (steve.distanceToSqr(player) > 60 * 60) add(pool, "he is far away from you now", "he cannot hear you from there", "you left him alone with me");
            else add(pool, "i wear his face better than he does", "when he sleeps, he is mine");
        }
        if (memory.counter("removed") > 0) add(pool, "you came back. they always come back", "how did it feel. the last time", "i remember how you ended");
        if (memory.counter("hunts_escaped") > 0) add(pool, "you got away from me last time", "last time was practice", "i know how you hide now");
        if (memory.breaches > 0) add(pool, "he ran from me. you saw", "he always runs");
        if (memory.flag("crossed")) add(pool, "you have been to the other side. it is still on you", "you left a door open over there");
        if (level.players().size() > 1) add(pool, "there is more than one of you. i only need one", "look at your friend. look closer");
    }

    /** He's a ghost of himself until he's out of the obsidian box. In the World That Left Behind he is all there. */
    private static void whatHeIs(List<String> pool, ServerLevel level, SteveMemory memory) {
        if (level.dimension() == dev.leftbehind.dream.DreamWorld.LEVEL) {
            add(pool, "here i was never taken out", "this is all of me. you came to where i am kept whole", "nothing here is a ghost except you");
        } else if (memory.flag(FREE)) {
            add(pool, "you felt the floor move. that was me, standing on it", "i have hands again", "i write it and it happens. watch",
                    "they took the commands away from everyone. they forgot to take mine", "you liked me better when you could see through me",
                    "that box was the only kind thing anyone built for you");
        } else {
            add(pool, "you are looking at half of me", "throw something at me. watch where it lands", "i have no hands here. not yet",
                    "you did not hear me walk. there was nothing to hear", "this is only the part that fits through the cracks",
                    "the rest of me is in a black box. you will find it. they always do");
        }
    }

    /** Set once he's out of the box, for good. Until then only his ghost walks here, half as strong. */
    public static final String FREE = "herobrine_free";

    private static final String[] BELOW = {
            "it is darker down here for you. not for me", "every tunnel ends somewhere", "dig a little deeper", "the stone remembers who dug it",
            "you stopped. it did not", "there is no wind down here. so what was that", "someone dug this before you", "you forgot the way out",
            "count your torches. i did", "you are digging toward me", "there is something behind this wall. keep going"};

    // ---- in a tunnel ------------------------------------------------------------------------------

    /** Said once he has been walking behind you for a while. */
    public static String behindYou(ServerPlayer player) {
        return pick(player, "you stopped. i did not", "do not turn around", "keep walking. i like this", "i am right behind the last torch",
                "you walk. i walk", "how far back does the light go");
    }

    /** Said when you turn round and walk at him. */
    public static String facedDown(ServerPlayer player) {
        return pick(player, "good. you looked", "brave. for now", "i can wait", "you will not always look in time");
    }

    // ---- the hunt ---------------------------------------------------------------------------------

    public static String huntBegins(ServerPlayer player) {
        return pick(player, "you looked too long.", "that is enough.", "i let you live this long.", "look at me. look.", "do not close your eyes.",
                "there. now you see me.");
    }

    /** He shows you what he is, and lets you go. */
    public static String warns(ServerPlayer player) {
        return pick(player, "not yet.", "i only wanted to see your face.", "now you know what i look like.", "tell steve i was here.",
                "remember this. i will.", "you are almost ready.");
    }

    public static String found(ServerPlayer player) {
        return pick(player, "there you are.", "i heard that.", "you moved.", "you should have held your breath.");
    }

    public static String lostSight(ServerPlayer player) {
        return pick(player, "where did you go.", "you cannot have gone far.", "hiding. good. i like this part.");
    }

    public static String searching(ServerPlayer player) {
        return pick(player, "i can hear you.", "come out.", "you are breathing too loud.", "i have all night.", "do not move. i dare you.",
                "i am looking right at you. or am i.", "he used to hide too.", "say something. anything.");
    }

    public static String givesUp(ServerPlayer player) {
        return pick(player, "next time.", "you will sleep eventually.", "keep hiding. it suits you.", "i will remember this place.");
    }

    public static String takes(ServerPlayer player) {
        return pick(player, "hold still.", "you were never here.", "i told you to stop looking.", "one less.");
    }

    private static void add(List<String> pool, String... lines) {
        pool.addAll(List.of(lines));
    }
}
