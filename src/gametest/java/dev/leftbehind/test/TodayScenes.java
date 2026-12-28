package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.SteveGear;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.today.Mods;
import dev.leftbehind.today.ShaderPayload;
import dev.leftbehind.today.Shaders;
import dev.leftbehind.today.TodayBook;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * Steve in today's Minecraft (LB_QUICK=today): which version this is and what's new, "what is this?" with things in your
 * hand and in front of you, mods (whatever is in the test game's mods folder), shaders, what he notices by himself, copper
 * tools, and trees that fall in one piece once he has seen it.
 */
final class TodayScenes {
    private TodayScenes() {}

    private static final String STEVE = "@e[type=leftbehind:original_steve,limit=1]";
    private static final List<String> WRONG = new ArrayList<>();

    static void run(ClientGameTestContext context, TestServerContext server) {
        WRONG.clear();
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 1000");
        // Only what's asked here: nothing he starts by himself.
        quiet(server, true);
        context.waitTicks(40);
        tiers(server);
        String only = System.getenv().getOrDefault("LB_TODAY", "talk,point,mods,sight,shaders,tree");
        if (only.contains("talk")) talk(context, server);
        if (only.contains("point")) point(context, server);
        if (only.contains("mods")) mods(context, server);
        if (only.contains("sight")) sight(context, server);
        if (only.contains("shaders")) shaders(context, server);
        if (only.contains("tree")) tree(context, server);
        if (!WRONG.isEmpty()) throw new AssertionError(WRONG.size() + " wrong:\n" + String.join("\n", WRONG));
    }

    private static void log(String what, Object... args) {
        LeftBehind.LOGGER.info("[today] " + what, args);
    }

    private static void check(boolean good, String what) {
        log("{} {}", good ? "ok" : "WRONG", what);
        if (!good) WRONG.add(what);
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static OriginalSteve steve(MinecraftServer s) {
        return StoryDirector.findSteve(s.overworld());
    }

    /** Holds back (or lets go) what he says by himself about new things and mods. */
    private static void quiet(TestServerContext server, boolean quiet) {
        server.runOnServer(s -> {
            SteveMemory m = SteveMemory.get(s);
            long far = s.overworld().getGameTime() + (quiet ? 20 * 3600 : 0);
            for (String c : new String[]{"cd_new_sight", "cd_today_muse", "cd_light_look"}) m.setCounter(c, far);
            m.setCounter("cd_remark_any", 0);
        });
    }

    private static String ask(ClientGameTestContext context, TestServerContext server, String text) {
        server.runCommand("execute at @p run tp " + STEVE + " ~-2 ~ ~-2");
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.RECENT.clear();
        });
        context.runOnClient(client -> client.player.connection.sendChat(text));
        for (int i = 0; i < 12; i++) {
            context.waitTicks(10);
            String all = server.computeOnServer(s -> String.join(" | ", SteveVoice.RECENT));
            if (!all.isEmpty()) return all;
        }
        return "";
    }

    private static boolean from(String said, String... pools) {
        for (String pool : pools) for (String line : TodayBook.get().pool(pool)) if (said.contains(line)) return true;
        return false;
    }

    /** Asks, and what he says has to hold one of these texts, or a line of one of these pools ("#pool"). */
    private static void expect(ClientGameTestContext context, TestServerContext server, String question, String... any) {
        String said = ask(context, server, question);
        boolean good = false;
        // He may have been in the middle of something of his own: then the answer comes after it.
        for (int i = 0; i < 12 && !good; i++) {
            for (String a : any) good |= a.startsWith("#") ? from(said, a.substring(1)) : said.contains(a);
            if (good) break;
            context.waitTicks(10);
            said = server.computeOnServer(s -> String.join(" | ", SteveVoice.RECENT));
        }
        check(good, "\"" + question + "\" -> " + said + (good ? "" : "   (wanted " + String.join(" or ", any) + ")"));
    }

    // ---- tools -------------------------------------------------------------------------------------

    private static void tier(String item, String kind, int want) {
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item)));
        int tier = kind.equals("armor") ? SteveGear.armorTier(s) : SteveGear.tierOf(s, kind);
        if (tier != want) check(false, item + " is a " + tier + ", should be " + want);
    }

    private static void tiers(TestServerContext server) {
        server.runOnServer(s -> {
            String[] made = {"wooden", "golden", "stone", "copper", "iron", "diamond", "netherite"};
            int[] want = {1, 1, 2, 2, 3, 4, 5};
            for (String kind : new String[]{"pickaxe", "axe", "shovel", "sword", "hoe"}) {
                for (int i = 0; i < made.length; i++) tier("minecraft:" + made[i] + "_" + kind, kind, want[i]);
                tier("minecraft:stick", kind, 0);
            }
            for (String part : new String[]{"helmet", "chestplate", "leggings", "boots"}) {
                tier("minecraft:leather_" + part, "armor", 1);
                tier("minecraft:copper_" + part, "armor", 2);
                tier("minecraft:iron_" + part, "armor", 3);
                tier("minecraft:diamond_" + part, "armor", 4);
            }
            for (String bad : new String[]{"rotten_flesh", "chicken", "spider_eye", "pufferfish", "poisonous_potato", "suspicious_stew"}) {
                if (!SteveGear.sickening(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(bad))))) check(false, bad + " makes you sick");
            }
            for (String good : new String[]{"bread", "cooked_beef", "apple", "golden_apple", "honey_bottle", "baked_potato"}) {
                if (SteveGear.sickening(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(good))))) check(false, good + " is fine to eat");
            }
        });
        log("tiers checked");
    }

    // ---- talk -------------------------------------------------------------------------------------

    private static void talk(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("clear @a");
        server.runCommand("execute at @p run tp @p ~ ~ ~ 0 -60");
        expect(context, server, "steve what version is this?", "Twenty-six point three");
        expect(context, server, "is this the latest version of minecraft", "#newer");
        expect(context, server, "what version are we on", "Twenty-six point three");
        String first = ask(context, server, "whats new in minecraft?");
        String second = ask(context, server, "what else is new in minecraft");
        check(first.contains("26.3, Wilderness Bound") && !second.isEmpty() && !second.equals(first), "news: " + first + " / " + second);
        expect(context, server, "have you seen the new update", "26.", "1.21");
        expect(context, server, "what was minecraft like in the old days?", "#old_days", "pork chop", "ninety kinds");
        expect(context, server, "do you miss the old minecraft?", "#miss_it");
        expect(context, server, "do you like the new minecraft?", "#like_new");
        expect(context, server, "do you remember 1.13?", "1.13");
        expect(context, server, "what did 1.16.5 add", "1.16");
        expect(context, server, "beta 1.7.3 was the best", "#old_days", "pork chop", "ninety kinds", "1.7", "beta");
        expect(context, server, "what do you think about 26.4", "#not_yet");
        expect(context, server, "have you heard of minecraft 27.1", "#unknown_version");
        expect(context, server, "i loved the nether update", "1.16");
        expect(context, server, "what do you know about caves and cliffs", "1.17", "1.18");
        expect(context, server, "when was the creaking added?", "1.21.4");
        expect(context, server, "what version did bees come in", "1.15", "Bees");
        expect(context, server, "how old are creepers", "#age_old");
        expect(context, server, "what is a mace?", say("minecraft:mace"));
        expect(context, server, "tell me about the pale garden", say("biome:pale_garden"));
        expect(context, server, "what is bamboo mosaic", "1.20");
        expect(context, server, "do you know what a happy ghast is", say("minecraft:happy_ghast"));
        // What he answered before still gets its own answer.
        String[] others = {"how are you", "what is your name", "what should we do", "where is iron?", "do you have wood", "who is herobrine", "what is this place", "do you like me", "thanks steve",
                "what are you doing", "how do i make a torch", "what do you remember?", "are you okay", "is it night", "i built this house", "do you like this", "what time is it", "that is new", "i need new shoes", "can you see the light",
                "do you know what i mean", "what is that supposed to mean", "come here", "tell me a story"};
        String[] pools = {"version", "version_26.3", "newer", "not_yet", "unknown_version", "like_new", "mods_first", "mods_like", "mods_count", "no_mods", "not_installed", "mod_item", "look_nothing",
                "shaders.ask_none", "shaders.ask_off", "shaders.ask_on", "shaders.ask_hollow", "age_old", "age_later", "age_new"};
        for (String o : others) {
            String said = ask(context, server, o);
            check(!said.isEmpty() && !from(said, pools), "still \"" + o + "\" -> " + said);
            server.runCommand("leftbehind summon");
        }
        // Whatever "come here" and "what should we do" started.
        ask(context, server, "steve stop");
    }

    // ---- what is this? --------------------------------------------------------------------------

    private static void hold(TestServerContext server, String item) {
        server.runCommand("item replace entity @p weapon.mainhand with " + item);
    }

    private static void point(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("clear @a");
        server.runCommand("execute at @p run tp @p ~ ~ ~ 0 -70");
        context.waitTicks(5);
        expect(context, server, "what is this?", "#look_nothing");
        hold(server, "minecraft:mace");
        context.waitTicks(5);
        expect(context, server, "what is this?", say("minecraft:mace"));
        hold(server, "minecraft:bamboo_mosaic");
        context.waitTicks(5);
        expect(context, server, "do you know what this is", "1.20");
        expect(context, server, "is this from a mod?", "#not_mod");
        hold(server, "minecraft:diamond");
        context.waitTicks(5);
        expect(context, server, "what am i holding", "#age_old");
        // The creature in front of you, not the diamond in your hand.
        server.runCommand("execute at @p run tp @p ~ ~ ~ 0 0");
        server.runCommand("execute at @p run summon minecraft:creaking ~ ~ ~4 {NoAI:1b,Silent:1b,Tags:[\"shown\"]}");
        context.waitTicks(10);
        expect(context, server, "whats that thing?", say("minecraft:creaking"));
        context.takeScreenshot("200_what_is_that");
        // The same through a window, and through something you can walk through.
        for (String between : new String[]{"glass", "cobweb"}) {
            server.runCommand("execute at @p run fill ~-1 ~1 ~2 ~1 ~2 ~2 minecraft:" + between);
            context.waitTicks(10);
            expect(context, server, "whats that?", say("minecraft:creaking"));
        }
        server.runCommand("execute at @p run fill ~-1 ~1 ~2 ~1 ~2 ~2 minecraft:air");
        server.runCommand("kill @e[tag=shown]");
        server.runCommand("execute at @p run fill ~-1 ~ ~3 ~1 ~2 ~3 minecraft:sulfur");
        context.waitTicks(10);
        expect(context, server, "steve what is this block", say("minecraft:sulfur"));
        server.runCommand("execute at @p run fill ~-1 ~ ~3 ~1 ~2 ~3 minecraft:cobblestone");
        server.runCommand("clear @a");
        context.waitTicks(10);
        expect(context, server, "what is this?", "#age_old");
        server.runCommand("execute at @p run fill ~-1 ~ ~3 ~1 ~2 ~3 minecraft:air");
    }

    private static String say(String id) {
        TodayBook.Thing t = TodayBook.get().thing(id);
        return t == null ? "(nothing written for " + id + ")" : t.say().getFirst();
    }

    // ---- mods ------------------------------------------------------------------------------------

    private static void mods(ClientGameTestContext context, TestServerContext server) {
        List<Mods.Mod> all = Mods.list();
        for (Mods.Mod m : all) {
            log("mod {} = {} ({} blocks, {} items, {} creatures), {}: {}", m.id(), m.name(), m.blocks(), m.items(), m.creatures(),
                    Mods.kind(m) == null ? "no kind" : Mods.kind(m).id(), Mods.say(m).getFirst());
        }
        if (all.isEmpty()) {
            expect(context, server, "do you know i have mods installed?", "#no_mods");
            expect(context, server, "which mods do i have", "#no_mods");
            return;
        }
        expect(context, server, "which mods do i have?", all.getFirst().name());
        expect(context, server, "do you know i installed mods?", "#mods_first");
        expect(context, server, "do you like the mods", "#mods_like");
        expect(context, server, "do we have the gibberish mod", "#not_installed");
        for (Mods.Mod m : all) {
            if (m.name().length() < 6) continue;
            String said = ask(context, server, "what do you think of " + m.name() + "?");
            check(said.contains(m.name()) && Mods.say(m).stream().anyMatch(said::contains), "about " + m.name() + " -> " + said);
        }
        // One of everything they brought, held up and asked about.
        for (Mods.Mod m : all) {
            if (m.items() == 0) continue;
            List<String> some = server.computeOnServer(s -> {
                List<String> out = new ArrayList<>();
                List<Identifier> ids = BuiltInRegistries.ITEM.keySet().stream().filter(i -> i.getNamespace().equals(m.id())).sorted().toList();
                for (int i = 0; i < 4; i++) out.add(ids.get((int) ((i + 0.5) * ids.size() / 4)).toString());
                return out;
            });
            for (String id : some.stream().distinct().toList()) {
                hold(server, id);
                context.waitTicks(4);
                String said = ask(context, server, "what is this?");
                context.waitTicks(30);
                said = server.computeOnServer(s -> String.join(" | ", SteveVoice.RECENT));
                check(said.contains(m.name()), id + " -> " + said);
            }
        }
        String[][] things = {
                {"farmersdelight:cooking_pot", "how do you make a cooking pot"}, {"farmersdelight:tomato_sauce", "how do i make tomato sauce"}, {"farmersdelight:diamond_knife", "what is a diamond knife"},
                {"waystones:waystone", "what is a waystone"}, {"immersiveores:vulpus_pickaxe", "what am i holding"}, {"immersiveores:vulpus_ore", "what is this"},
                {"naturalist:snail_shell", "what is this"}, {"biomesoplenty:fir_log", "what is this"}};
        for (String[] t : things) {
            if (!server.computeOnServer(s -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(t[0])))) continue;
            hold(server, t[0]);
            context.waitTicks(4);
            ask(context, server, t[1]);
            context.waitTicks(40);
            log("\"{}\" with {} -> {}", t[1], t[0], server.computeOnServer(s -> String.join(" | ", SteveVoice.RECENT)));
        }
        server.runCommand("clear @a");
    }

    // ---- what he notices -----------------------------------------------------------------------

    private static String waits(ClientGameTestContext context, TestServerContext server, int ticks, String... any) {
        for (int i = 0; i < ticks / 10; i++) {
            context.waitTicks(10);
            String all = server.computeOnServer(s -> String.join(" | ", SteveVoice.RECENT));
            for (String a : any) if (a.startsWith("#") ? from(all, a.substring(1)) : all.contains(a)) return all;
        }
        return "";
    }

    private static void fresh(TestServerContext server) {
        server.runCommand("execute at @p run tp " + STEVE + " ~-2 ~ ~-1");
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.RECENT.clear();
            dev.leftbehind.talk.Talk.reset();
            dev.leftbehind.story.Manners.rested(SteveMemory.get(s));
        });
        quiet(server, false);
        server.runOnServer(s -> SteveMemory.get(s).setCounter("cd_today_muse", s.overworld().getGameTime() + 72000));
    }

    private static void sight(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("clear @a");
        server.runCommand("execute at @p run tp @p ~ ~ ~ 0 0");
        server.runOnServer(s -> {
            SteveMemory m = SteveMemory.get(s);
            for (String id : TodayBook.get().thing("minecraft:warden").ids()) m.clearFlag("met:" + id);
            m.clearFlag("met:minecraft:bee");
        });
        // If he says hello first, he's quiet for a while after it. That's not what this is about.
        fresh(server);
        context.waitTicks(40);
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.RECENT.clear();
            dev.leftbehind.story.Manners.rested(SteveMemory.get(s));
        });
        server.runCommand("execute at @p run summon minecraft:bee ~2 ~1 ~4 {NoAI:1b,Silent:1b,Tags:[\"shown\"]}");
        TodayBook.Thing bee = TodayBook.get().thing("minecraft:bee");
        String see = bee == null ? "" : (bee.see().isEmpty() ? bee.say() : bee.see()).getFirst();
        String said = waits(context, server, 200, see);
        check(!said.isEmpty(), "sees a bee -> " + said + " (" + see + ")");
        context.takeScreenshot("201_first_bee");
        // Only once.
        fresh(server);
        String again = waits(context, server, 120, see);
        check(again.isEmpty(), "and doesn't say it twice " + again);
        server.runCommand("kill @e[tag=shown]");
        for (Mods.Mod m : Mods.list()) {
            if (m.items() == 0) continue;
            String id = server.computeOnServer(s -> BuiltInRegistries.ITEM.keySet().stream().filter(i -> i.getNamespace().equals(m.id())).sorted().toList().getLast().toString());
            hold(server, id);
            fresh(server);
            String about = waits(context, server, 120, "#mod_see_item", "#mod_see_block");
            check(about.contains(m.name()), "sees " + id + " in your hand -> " + about);
        }
        // By himself, when nothing is going on: that there are mods, or how it was.
        server.runCommand("clear @a");
        fresh(server);
        server.runCommand("time set noon");
        server.runOnServer(s -> SteveMemory.get(s).setCounter("cd_today_muse", 1));
        String muse = "";
        for (int i = 0; i < 180 && muse.isEmpty(); i++) {
            context.waitTicks(20);
            muse = server.computeOnServer(s -> SteveMemory.get(s).counter("cd_today_muse") > 1 ? String.join(" | ", SteveVoice.RECENT) : "");
        }
        check(!muse.isEmpty(), "thinks aloud -> " + muse);
        quiet(server, true);
    }

    // ---- shaders ----------------------------------------------------------------------------------

    private static void shaders(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("clear @a");
        server.runCommand("execute at @p run tp @p ~ ~ ~ 0 0");
        boolean iris = FabricLoader.getInstance().isModLoaded("iris");
        if (iris && System.getenv("LB_PACK") != null) {
            fresh(server);
            context.runOnClient(c -> pack(System.getenv("LB_PACK")));
            String first = waits(context, server, 400, "#shaders.hollow_first", "#shaders.on_first");
            check(!first.isEmpty(), "a pack turned on in Iris -> " + first);
            context.takeScreenshot("202_first_light");
        }
        context.waitTicks(40);
        boolean possible = server.computeOnServer(s -> Shaders.possible(me(s)));
        boolean on = server.computeOnServer(s -> Shaders.on(me(s)));
        log("iris {}; he knows: possible {}, on {}, pack \"{}\"", iris, possible, on, server.computeOnServer(s -> Shaders.pack(me(s))));
        check(possible == iris, "he knows whether there are shaders to turn on");
        if (on) {
            expect(context, server, "do you like the shaders?", "#shaders.ask_hollow", "#shaders.ask_on");
            // The real switch.
            fresh(server);
            context.runOnClient(c -> iris(false));
            String off = waits(context, server, 300, "#shaders.off_first", "#shaders.off", "#shaders.hollow_off");
            check(!off.isEmpty(), "shaders turned off in Iris -> " + off);
            fresh(server);
            context.runOnClient(c -> iris(true));
            String back = waits(context, server, 400, "#shaders.hollow_first", "#shaders.hollow_on", "#shaders.on", "#shaders.on_first");
            check(!back.isEmpty(), "and on again -> " + back);
            context.takeScreenshot("203_shaders_on_again");
            return;
        }
        expect(context, server, "do you like the shaders?", iris ? "#shaders.ask_off" : "#shaders.ask_none");
        // As if Iris had told us.
        change(context, server, true, "Hollowlight-v0.18.zip", "shaders.hollow_first");
        expect(context, server, "what do you think of hollowlight", "#shaders.ask_hollow");
        change(context, server, false, "", "shaders.off_first");
        change(context, server, true, "ComplementaryReimagined_r5.5.zip", "shaders.on");
        String name = server.computeOnServer(s -> Shaders.pack(me(s)));
        check(name.equals("ComplementaryReimagined"), "the pack's name is " + name);
        change(context, server, true, "Hollowlight-v0.18.zip", "shaders.hollow_on");
        change(context, server, false, "", "shaders.hollow_off");
        // What there is to see at sundown.
        change(context, server, true, "Hollowlight-v0.18.zip", "shaders.hollow_on");
        // He has already sat down with you for a sunset today: while he does that, he's quiet.
        server.runOnServer(s -> SteveMemory.get(s).cooldown("sunset", s.overworld().getGameTime(), 20000));
        // He only remarks on it now and then (one chance in twelve each time he looks), so the evening lasts a while here.
        String sun = "";
        for (int i = 0; i < 6 && sun.isEmpty(); i++) {
            server.runCommand("time set 12000");
            fresh(server);
            sun = waits(context, server, 20 * 40, "#shaders.sunset");
        }
        check(!sun.isEmpty(), "sundown in this light -> " + sun);
        server.runCommand("time set 1000");
        server.runOnServer(s -> Shaders.receive(me(s), new ShaderPayload(false, false, "")));
        quiet(server, true);
    }

    private static void change(ClientGameTestContext context, TestServerContext server, boolean on, String pack, String pool) {
        fresh(server);
        server.runOnServer(s -> {
            SteveMemory m = SteveMemory.get(s);
            m.setCounter("cd_light_look", s.overworld().getGameTime() + 20 * 600);
            for (String k : new String[]{"on", "off", "hollow_on", "hollow_off", "on_first", "off_first", "hollow_first", "changed"}) m.setCounter("cd_remark_light_" + k, 0);
            Shaders.receive(me(s), new ShaderPayload(true, on, pack));
        });
        String said = waits(context, server, 400, "#" + pool);
        check(!said.isEmpty(), pool + " -> " + said);
    }

    /** Puts a shader pack into the test game's folder and turns it on, the way Iris' own screen does. */
    private static void pack(String path) {
        try {
            java.nio.file.Path from = java.nio.file.Path.of(path);
            java.nio.file.Path folder = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
            java.nio.file.Files.createDirectories(folder);
            java.nio.file.Files.copy(from, folder.resolve(from.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Object config = Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
            config.getClass().getMethod("setShaderPackName", String.class).invoke(config, from.getFileName().toString());
            iris(true);
        } catch (java.io.IOException | ReflectiveOperationException e) {
            throw new AssertionError("Couldn't turn the shader pack on", e);
        }
    }

    private static void iris(boolean on) {
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Object config = iris.getMethod("getIrisConfig").invoke(null);
            config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, on);
            // Reloading reads the file again.
            config.getClass().getMethod("save").invoke(config);
            iris.getMethod("reload").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Couldn't switch Iris", e);
        }
    }

    // ---- pictures ------------------------------------------------------------------------------------

    /** Pictures in a real world, with whatever mods and shader pack are there (LB_TODAY=film). */
    static void film(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("gamerule send_command_feedback false");
        server.runCommand("gamerule advance_time false");
        BlockPos open = server.computeOnServer(TodayScenes::clearing);
        log("a clearing for the pictures: {}", open);
        context.waitTicks(100);
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        server.runCommand("time set 11300");
        quiet(server, true);
        // Drawn by the processor here: a small world is enough for a picture of two people talking.
        context.runOnClient(c -> c.options.renderDistance().set(5));
        context.waitTicks(200);
        ask(context, server, "hey steve");
        if (open != null) server.runCommand("tp " + STEVE + " " + (open.getX() + 0.5) + " " + open.getY() + " " + (open.getZ() + 0.5));
        server.runCommand("execute as @p run steve stay");
        context.waitTicks(200);
        server.runOnServer(s -> SteveMemory.get(s).setFlag("journal_given"));
        if (System.getenv("LB_PACK") != null) {
            stand(context, server, 4);
            quiet(server, false);
            context.runOnClient(c -> pack(System.getenv("LB_PACK")));
            waits(context, server, 600, "#shaders.hollow_first", "#shaders.on_first");
            context.waitTicks(100);
            context.takeScreenshot("210_the_light");
            quiet(server, true);
        }
        server.runCommand("time set 9000");
        String[][] shots = {{"what version is this?", ""}, {"steve what is that?", "minecraft:creaking"}, {"what is this?", "waystones:waystone"}, {"whats that?", "naturalist:moose"},
                {"which mod is this from?", "farmersdelight:cooking_pot"}};
        int n = 211;
        for (String[] shot : shots) {
            boolean there = shot[1].isEmpty() || server.computeOnServer(s -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(shot[1])) || BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(shot[1])));
            if (!there) continue;
            server.runCommand("clear @a");
            server.runCommand("kill @e[tag=shown]");
            stand(context, server, 4);
            BlockPos beside = server.computeOnServer(s -> steve(s).blockPosition().offset(steve(s).getDirection().getClockWise().getUnitVec3i().multiply(2)));
            boolean mob = !shot[1].isEmpty() && server.computeOnServer(s -> BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(shot[1])));
            if (mob) {
                server.runCommand("summon " + shot[1] + " " + (beside.getX() + 0.5) + " " + beside.getY() + " " + (beside.getZ() + 0.5) + " {NoAI:1b,Silent:1b,Tags:[\"shown\"]}");
                context.waitTicks(10);
                server.runCommand("execute as @p at @s anchored eyes run tp @s ~ ~ ~ facing entity @e[tag=shown,limit=1] eyes");
            } else if (!shot[1].isEmpty()) hold(server, shot[1]);
            context.waitTicks(20);
            server.runOnServer(s -> {
                SteveVoice.reset();
                SteveVoice.RECENT.clear();
            });
            context.runOnClient(client -> client.player.connection.sendChat(shot[0]));
            for (int i = 0; i < 12 && server.computeOnServer(s -> SteveVoice.RECENT.isEmpty()); i++) context.waitTicks(10);
            context.waitTicks(70);
            log("{} -> {}", shot[0], server.computeOnServer(s -> String.join(" | ", SteveVoice.RECENT)));
            context.takeScreenshot(n++ + "_" + (shot[1].isEmpty() ? "version" : shot[1].substring(shot[1].indexOf(':') + 1)));
        }
    }

    /** Flat ground with nothing over it, with one of the newest forests around it if there's one near. You're put there. */
    private static BlockPos clearing(MinecraftServer s) {
        var level = s.overworld();
        var you = level.players().getFirst();
        for (String biome : new String[]{"dappled_forest", "cherry_grove", "meadow", "plains"}) {
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, Identifier.withDefaultNamespace(biome));
            var found = level.findClosestBiome3d(b -> b.is(key), you.blockPosition(), 3000, 32, 64);
            if (found == null) continue;
            BlockPos at = found.getFirst();
            for (int r = 0; r <= 48; r += 4) for (int dx = -r; dx <= r; dx += 4) for (int dz = -r; dz <= r; dz += 4) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                BlockPos p = flat(level, at.getX() + dx, at.getZ() + dz);
                if (p == null) continue;
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "tp @a " + p.getX() + " " + p.getY() + " " + p.getZ());
                // The reeds and the tall grass go, so there's something to see.
                for (BlockPos q : BlockPos.betweenClosed(p.offset(-9, -2, -9), p.offset(9, 6, 9))) {
                    if (!level.getBlockState(q).isAir() && level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getFluidState(q).isEmpty()) level.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
                }
                return p;
            }
        }
        return null;
    }

    private static BlockPos flat(net.minecraft.server.level.ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
        for (int dx = -6; dx <= 6; dx += 2) for (int dz = -6; dz <= 6; dz += 2) {
            level.getChunk(x + dx >> 4, z + dz >> 4);
            int h = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz);
            BlockPos under = new BlockPos(x + dx, h - 1, z + dz);
            if (Math.abs(h - y) > 1 || !level.getFluidState(under).isEmpty() || level.getBlockState(under).is(net.minecraft.tags.BlockTags.LEAVES)) return null;
        }
        return new BlockPos(x, y, z);
    }

    /** In front of Steve, both looking at each other. */
    private static void stand(ClientGameTestContext context, TestServerContext server, int away) {
        server.runOnServer(s -> LeftBehindClientTest.see(s, steve(s).position().add(0, 1.2, 0), away, Math.PI, 0));
        context.waitTicks(30);
        server.runCommand("execute as " + STEVE + " at @s anchored eyes run tp @s ~ ~ ~ facing entity @p eyes");
        context.waitTicks(10);
    }

    // ---- trees that fall ---------------------------------------------------------------------------

    private static int ores(MinecraftServer s, BlockPos at) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(at, at.offset(1, 1, 1))) if (s.overworld().getBlockState(p).is(Blocks.COAL_ORE)) n++;
        return n;
    }

    /** The same with ore: one hit, and the whole vein is out. */
    private static void vein(ClientGameTestContext context, TestServerContext server, BlockPos at) {
        hold(server, "minecraft:iron_pickaxe");
        fresh(server);
        server.runOnServer(s -> {
            for (BlockPos p : BlockPos.betweenClosed(at, at.offset(1, 1, 1))) s.overworld().setBlock(p, Blocks.COAL_ORE.defaultBlockState(), 3);
        });
        context.waitTicks(10);
        server.runOnServer(s -> {
            me(s).gameMode.destroyBlock(at);
            for (BlockPos p : BlockPos.betweenClosed(at, at.offset(1, 1, 1))) s.overworld().destroyBlock(p, false);
        });
        String saw = waits(context, server, 400, "#vein_out");
        check(!saw.isEmpty() && server.computeOnServer(s -> SteveMemory.get(s).flag("veins_fall")), "sees a whole vein come out -> " + saw);
        BlockPos his = at.offset(-5, 0, 3);
        server.runOnServer(s -> {
            for (BlockPos p : BlockPos.betweenClosed(his, his.offset(1, 1, 1))) s.overworld().setBlock(p, Blocks.COAL_ORE.defaultBlockState(), 3);
            steve(s).work().give(new ItemStack(net.minecraft.world.item.Items.STONE_PICKAXE));
        });
        // He was told to stay: asking for something ends that.
        String answer = ask(context, server, "steve get me 8 coal");
        int most = 0;
        int before = 8;
        for (int i = 0; i < 20 * 60 && before > 0; i++) {
            context.waitTicks(1);
            int now = server.computeOnServer(s -> ores(s, his));
            most = Math.max(most, before - now);
            before = now;
        }
        check(most >= 6, "he takes a whole vein himself: " + most + " at once, " + before + " left; " + answer + " (" + server.computeOnServer(s -> steve(s).work().describe(s.overworld())) + ")");
    }

    private static int logs(MinecraftServer s, BlockPos at) {
        int n = 0;
        for (int y = 0; y < 6; y++) if (s.overworld().getBlockState(at.above(y)).is(net.minecraft.tags.BlockTags.LOGS)) n++;
        return n;
    }

    private static void plant(MinecraftServer s, BlockPos at) {
        for (int y = 0; y < 6; y++) s.overworld().setBlock(at.above(y), Blocks.OAK_LOG.defaultBlockState(), 3);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, 4, -1), at.offset(1, 6, 1))) if (s.overworld().getBlockState(p).isAir()) s.overworld().setBlock(p, Blocks.OAK_LEAVES.defaultBlockState(), 3);
    }

    private static void tree(ClientGameTestContext context, TestServerContext server) {
        boolean mod = FabricLoader.getInstance().isModLoaded("fallingtree");
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        hold(server, "minecraft:iron_axe");
        server.runCommand("execute at @p run tp @p ~ ~ ~ 0 0");
        fresh(server);
        BlockPos at = server.computeOnServer(s -> me(s).blockPosition().offset(0, 0, 2));
        server.runOnServer(s -> plant(s, at));
        context.waitTicks(10);
        server.runOnServer(s -> {
            me(s).gameMode.destroyBlock(at);
            // Without the mod: the same thing, by hand.
            if (!mod) for (int y = 1; y < 6; y++) s.overworld().destroyBlock(at.above(y), false);
        });
        String saw = waits(context, server, 400, "#tree_fell");
        boolean learned = server.computeOnServer(s -> SteveMemory.get(s).flag("trees_fall"));
        check(learned && !saw.isEmpty(), "sees a whole tree fall (" + (mod ? "with FallingTree" : "by hand") + ") -> " + saw + ", logs left " + server.computeOnServer(s -> logs(s, at)));
        // Now he does it himself.
        BlockPos his = at.offset(6, 0, 4);
        server.runOnServer(s -> {
            plant(s, his);
            steve(s).work().give(new ItemStack(net.minecraft.world.item.Items.IRON_AXE));
        });
        ask(context, server, "steve get me 6 wood");
        int steps = 0;
        int most = 0;
        int before = 6;
        for (int i = 0; i < 20 * 60 && before > 0; i++) {
            context.waitTicks(1);
            int now = server.computeOnServer(s -> logs(s, his));
            if (now < before) {
                steps++;
                most = Math.max(most, before - now);
            }
            before = now;
        }
        check(before == 0 && most >= 4, "he fells a whole tree himself: " + steps + " cuts, " + most + " logs at once, " + before + " left; " + server.computeOnServer(s -> String.join(" | ", SteveVoice.RECENT)));
        // It stops working for you: he goes back to one at a time.
        if (!mod) {
            ask(context, server, "steve stop");
            ask(context, server, "steve stay here");
            for (int i = 0; i < 3; i++) {
                server.runOnServer(s -> {
                    plant(s, at);
                    me(s).gameMode.destroyBlock(at);
                });
                context.waitTicks(80);
            }
            check(!server.computeOnServer(s -> SteveMemory.get(s).flag("trees_fall")), "three trees stay up, and he's back to one log at a time");
            server.runOnServer(s -> {
                for (int y = 0; y < 6; y++) s.overworld().setBlock(at.above(y), Blocks.AIR.defaultBlockState(), 3);
            });
        }
        vein(context, server, at);
        server.runCommand("gamemode creative @a");
    }
}
