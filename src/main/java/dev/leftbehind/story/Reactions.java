package dev.leftbehind.story;

import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.Remnant;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SanityStage;
import dev.leftbehind.memory.SteveMemory;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Steve's feedback on the world: what he says about the things you hand him, the things you say,
 * and the things he watches you do.
 */
public final class Reactions {
    private static final Map<UUID, Vec3> LAST_POSITION = new HashMap<>();
    private static final Map<UUID, Integer> STILL_SECONDS = new HashMap<>();
    private static final Map<UUID, Float> HEALTH = new HashMap<>();
    /** Creepers that were about to go off a second ago. */
    private static final java.util.Set<net.minecraft.world.entity.monster.Creeper> FUSES = new java.util.HashSet<>();

    private Reactions() {}

    // ---- remarks --------------------------------------------------------------------

    /** Something he sees and says one thing about, if he has been quiet for long enough and hasn't said it before. See Manners. */
    public static boolean remark(OriginalSteve steve, String key, int cooldownSeconds, String... lines) {
        return Manners.speak(steve, Manners.Why.REMARK, key, cooldownSeconds, lines);
    }

    /** The same, with words of the moment (a name) in what's written that aren't in the recording. */
    public static boolean remarkAs(OriginalSteve steve, String key, int cooldownSeconds, String before, String voiced, String after) {
        return Manners.speak(steve, Manners.Why.REMARK, key, cooldownSeconds, before, after, java.util.List.of(voiced));
    }

    /** A dry word about what just happened to you. */
    public static boolean quip(OriginalSteve steve, String key, int cooldownSeconds, String... lines) {
        return Manners.speak(steve, Manners.Why.QUIP, key, cooldownSeconds, lines);
    }

    /** Danger you may not have seen. */
    public static boolean warn(OriginalSteve steve, String key, int cooldownSeconds, String... lines) {
        return Manners.speak(steve, Manners.Why.WARNING, key, cooldownSeconds, lines);
    }

    /** Something you have to know, or an answer to what you just did. */
    public static boolean tell(OriginalSteve steve, String key, int cooldownSeconds, String... lines) {
        return Manners.speak(steve, Manners.Why.NEED, key, cooldownSeconds, lines);
    }

    /** Herobrine, or something of his. */
    public static boolean story(OriginalSteve steve, String key, int cooldownSeconds, String... lines) {
        return Manners.speak(steve, Manners.Why.STORY, key, cooldownSeconds, lines);
    }

    /** What he's doing himself: the first time he does it, and otherwise he just does it. */
    public static boolean work(OriginalSteve steve, String key, String... lines) {
        return Manners.speak(steve, Manners.Why.WORK, "work_" + key, 600, lines);
    }

    /** Nothing happened, and he says something anyway. Rare: most of the time he beatboxes, or nothing. */
    public static void idleThought(OriginalSteve steve, SteveMemory memory, ServerLevel level) {
        boolean near = false;
        for (ServerPlayer p : level.players()) if (p.distanceToSqr(steve) < 16 * 16) near = true;
        if (!near) return;
        int act = memory.act();
        SanityStage stage = memory.sanityStage();
        if (stage.atMost(SanityStage.FRAYING)) {
            story(steve, "idle", 240, "Who said that? ...you didn't say that. Right.", "There are two of you. No. One. One of you.",
                    "I keep forgetting something important.", "Was that tree there yesterday?", "He was standing right there. A moment ago.");
        } else if (stage == SanityStage.UNEASY) {
            // Uneasy: he counts, and repeats himself, and wants the lights on.
            if (level.isDarkOutside() && level.getMaxLocalRawBrightness(steve.blockPosition()) < 8
                    && story(steve, "lights", 600, "Can you put a torch down? Here. Right here.", "It's too dark here. He likes it dark.",
                            "Leave the torches on tonight. All of them.")) {
                return;
            }
            thought(steve, "One, two, three, four. One, two, three... four. Still four.", "This place feels familiar.",
                    "Has this world always been here?", "I said that already, didn't I?");
        } else {
            // Most of the time he beatboxes. Nothing else to add.
            if (level.getRandom().nextInt(3) != 0) return;
            if (act >= 3) {
                thought(steve, "He's not here right now. I'd know.", "I counted the chickens. One is missing. One is always missing.",
                        "If I stand very still, the day lasts longer.");
            } else if (act == 2) {
                thought(steve, "I keep nearly remembering something.", "There used to be more people. I think.", "Do you hear that? No. Never mind.");
            } else {
                thought(steve, "I like it here.", "Nice clouds. They're all square. Have you noticed?");
            }
            WitBook.say(steve, "thoughts", Manners.Why.THOUGHT, 600);
        }
    }

    private static void thought(OriginalSteve steve, String... lines) {
        Manners.speak(steve, Manners.Why.THOUGHT, "idle", 600, lines);
    }

    /** Once a second: things he notices about players who are close to him. */
    public static void watchPlayers(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        bang(level, steve);
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive() || player.distanceToSqr(steve) > 12 * 12 || !steve.hasLineOfSight(player)) continue;
            if (memory.anger(player.getUUID()).atLeast(AngerStage.RESENTMENT)) continue;
            UUID id = player.getUUID();
            Vec3 last = LAST_POSITION.put(id, player.position());
            int still = last != null && last.distanceToSqr(player.position()) < 0.01 ? STILL_SECONDS.getOrDefault(id, 0) + 1 : 0;
            STILL_SECONDS.put(id, still);
            Glances.hands(level, steve, memory, player);
            // You fell, and got up again.
            float health = player.getHealth();
            Float was = HEALTH.put(id, health);
            if (was != null && was - health >= 5f && health > 0f && player.getLastDamageSource() != null
                    && player.getLastDamageSource().is(net.minecraft.world.damagesource.DamageTypes.FALL)) {
                WitBook.say(steve, "fell", Manners.Why.QUIP, 300);
            }
            // You got away from him, and it's over. Give it a moment.
            long escaped = memory.counter("escaped_" + id), since = level.getGameTime() - escaped;
            if (escaped > 0 && since > 200 && since < 20 * 90 && StoryDirector.activeHerobrine() == null
                    && WitBook.say(steve, "after_him", Manners.Why.QUIP, 60)) memory.setCounter("escaped_" + id, 0);
            // He learns how you move by watching you do it.
            if (player.isSwimming() || (player.isInWater() && player.isSprinting())) {
                learnMove(steve, memory, "swim", "So that's how you swim. Kick, and keep your head up.");
            } else if (player.onClimbable() && !player.onGround()) {
                learnMove(steve, memory, "climb", "Hands, feet. Hands, feet. I see how you do it.");
            }
            if (player.isOnFire()) {
                if (!WitBook.say(steve, "on_fire", Manners.Why.QUIP, 1200)) {
                    warn(steve, "fire", 240, "You're on fire! Water! WATER!", "Roll! No, wait. Water!");
                }
            } else if (player.getHealth() < 7f && !player.isCreative() && !player.isUsingItem()) {
                tell(steve, "hurt", 420, "You're hurt. Eat something. Please.", "You look bad. Sit down. Do you sit down?",
                        "Don't die. I mean, you'd come back. But don't.");
            } else if (still == 90) {
                if (!WitBook.say(steve, "afk", Manners.Why.REMARK, 300)) remark(steve, "afk", 300, "Are you still in there?", "Hello? ...they do this sometimes. They just stop.", "I'll wait.");
            } else if (player.isShiftKeyDown() && still < 2 && level.getRandom().nextInt(40) == 0) {
                remark(steve, "sneak", 240, "Why are you walking like that? Are we hiding?", "Should I be quiet too?");
            } else if (player.isSprinting() && level.getRandom().nextInt(60) == 0) {
                remark(steve, "sprint", 300, "Where's the hurry?", "Is something behind you? ...is something behind ME?");
            } else {
                inTheMoment(level, steve, memory, player, still);
            }
        }
    }

    /** A creeper went off near you, and you're both still standing. */
    private static void bang(ServerLevel level, OriginalSteve steve) {
        for (net.minecraft.world.entity.monster.Creeper c : FUSES) {
            // One that was killed isn't "discarded". One that blew up is.
            if (c.getRemovalReason() != net.minecraft.world.entity.Entity.RemovalReason.DISCARDED) continue;
            boolean built = false;
            for (BlockPos p : BlockPos.betweenClosed(c.blockPosition().offset(-6, -2, -6), c.blockPosition().offset(6, 5, 6))) {
                net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p);
                if (s.is(net.minecraft.tags.BlockTags.PLANKS) || s.is(net.minecraft.tags.BlockTags.DOORS)) {
                    built = true;
                    break;
                }
            }
            if (!built || !WitBook.say(steve, "creeper_hole", Manners.Why.QUIP, 120)) WitBook.say(steve, "creeper_bang", Manners.Why.QUIP, 120);
        }
        FUSES.clear();
        for (net.minecraft.world.entity.monster.Creeper c : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                steve.getBoundingBox().inflate(14), c -> c.isAlive() && (c.getSwellDir() > 0 || c.isIgnited()))) FUSES.add(c);
    }

    /** He saw you move in a way he didn't know. The first time, he says so. See SteveBody#skill. */
    public static void learnMove(OriginalSteve steve, SteveMemory memory, String move, String line) {
        if (memory.observe("saw_" + move) == 1) remark(steve, "saw_" + move, 5, line);
    }

    private static boolean behind(ServerPlayer player, net.minecraft.world.entity.Entity thing) {
        Vec3 to = thing.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        return to.dot(look) < 0.35;
    }

    /** What is happening to you right now, that he can see: what's near you, where you are, what you're doing. */
    private static void inTheMoment(ServerLevel level, OriginalSteve steve, SteveMemory memory, ServerPlayer player, int still) {
        if (level.getRandom().nextInt(3) != 0) return;
        net.minecraft.world.entity.monster.Monster threat = null;
        double best = 14 * 14;
        for (net.minecraft.world.entity.monster.Monster m : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class,
                player.getBoundingBox().inflate(14))) {
            double d = m.distanceToSqr(player);
            if (d < best && m.hasLineOfSight(player)) {
                best = d;
                threat = m;
            }
        }
        // He tells you what you can't see. What's in front of you, you can see for yourself.
        if (threat != null && behind(player, threat) && best < 10 * 10) {
            if (threat instanceof net.minecraft.world.entity.monster.Creeper) {
                warn(steve, "creeper", 120, "Green one! Behind you! Don't let it get close!", "That one hisses. Move. MOVE.");
            } else if (threat instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton) {
                warn(steve, "skeleton", 240, "Arrows! Get behind something!", "The bony one. Don't stand in the open.");
            } else if (threat instanceof net.minecraft.world.entity.monster.zombie.Zombie || threat instanceof net.minecraft.world.entity.monster.spider.Spider) {
                warn(steve, "behind", 240, "Behind you!");
            }
            return;
        }
        if (threat instanceof net.minecraft.world.entity.monster.Enderman) {
            remark(steve, "enderman", 600, "Don't look at the tall one. Same rule as him. Don't look.",
                    "The tall one. Look at your feet. Look at your feet.");
            return;
        }
        if (threat != null) return;
        BlockPos at = player.blockPosition();
        boolean lavaNear = false;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, -2, -3), at.offset(3, 1, 3))) {
            if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.LAVA)) {
                lavaNear = true;
                break;
            }
        }
        if (lavaNear) {
            warn(steve, "lava", 1800, "Lava. Careful. Everything you carry goes with you.", "Slowly. Slowly near the orange.");
        } else if (player.isInWater() && player.getAirSupply() < player.getMaxAirSupply() / 2) {
            warn(steve, "drowning", 60, "Up! Go up! You need air!", "Swim up! Now!");
        } else if (player.getFoodData().getFoodLevel() < 6 && !player.isCreative()) {
            tell(steve, "hungry", 900, "You're hungry. I can tell. Eat something.", "When did you last eat? Really eat?");
        } else if (player.getXRot() > 70f && player.getMainHandItem().is(net.minecraft.tags.ItemTags.PICKAXES) && still < 1
                && !level.canSeeSky(at.above()) && level.getRandom().nextInt(6) == 0) {
            if (!WitBook.say(steve, "dig_down", Manners.Why.QUIP, 600)) quip(steve, "dig_down", 600, "Don't dig straight down. Everyone knows that. I learned it the hard way.",
                    "Straight down? Really? There could be anything under there.");
        } else if (level.isDarkOutside() && level.canSeeSky(at.above()) && player.getArmorValue() == 0 && !player.isCreative()
                && level.getRandom().nextInt(4) == 0) {
            if (!WitBook.say(steve, "no_armor", Manners.Why.REMARK, 600)) remark(steve, "no_armor", 600, "No armour, at night, out here? You're braver than me.", "We should go in. It's not safe in the open.");
        } else if (player.getY() > level.getSeaLevel() + 50 && level.canSeeSky(at.above())) {
            remark(steve, "high", 600, "You can see everything from up here. Everything can see you, too.", "Don't stand at the edge.");
        } else if (level.isThundering()) {
            remark(steve, "thunder", 600, "I don't like thunder. Something always comes with it.", "Stay away from the tall trees.");
        } else if (player.getMainHandItem().is(net.minecraft.world.item.Items.DIAMOND_PICKAXE)) {
            remark(steve, "diamond_pick", 1200, "A diamond pickaxe. You've come a long way since the first night.");
        } else if (player.getMainHandItem().is(net.minecraft.world.item.Items.BOW) && player.isUsingItem()) {
            remark(steve, "bow", 300, "Breathe out, then let go. That's what I was told.", "Careful where you point that.");
        } else if (memory.act() >= 2 && level.getMaxLocalRawBrightness(at) < 4 && !level.canSeeSky(at.above())) {
            story(steve, "pitch_dark", 600, "I can't see you. Say something. Say anything.", "Light. Please. I need to see your face.");
        }
    }

    // ---- items ----------------------------------------------------------------------

    /** Reacts to an item he is shown. Returns false if he has nothing to say about it. */
    public static boolean item(OriginalSteve steve, ServerPlayer player, SteveMemory memory, Relationship r, ItemStack stack) {
        ServerLevel level = player.level();
        long time = level.getGameTime();
        if (r.stage().atLeast(AngerStage.PROVOCATION) && !stack.has(DataComponents.FOOD)) return false;
        // Just back from a crossing: a rose or a meal means something else right now.
        if (!r.stage().atLeast(AngerStage.PROVOCATION) && dev.leftbehind.dream.Aftermath.gift(steve, player, memory, stack)) return true;

        // The morning after: give him an axe back and he takes it like nothing happened.
        if (stack.is(ItemTags.AXES) && steve.getMainHandItem().isEmpty()) {
            steve.setItemSlot(EquipmentSlot.MAINHAND, stack.split(1));
            r.addTrust(4f);
            SteveVoice.steve(steve, "Where did mine go? I had it yesterday.");
            return true;
        }
        // A woven bandage: he lets you wrap his hands.
        if (stack.is(dev.leftbehind.registry.ModItems.WOVEN_BANDAGE)) {
            if (steve.getHealth() >= steve.getMaxHealth()) return say(steve, memory, r, time, "bandage_fine", "I'm all right. Keep it. You'll need it more than me.");
            stack.shrink(1);
            steve.heal(8.0F);
            steve.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 100, 0));
            level.playSound(null, steve.getX(), steve.getY(), steve.getZ(), dev.leftbehind.registry.ModSounds.BANDAGE, net.minecraft.sounds.SoundSource.NEUTRAL, 0.8F, 1.0F);
            r.addTrust(3f);
            if (memory.setFlag("bandaged")) SteveVoice.steve(steve, "Beast Boy wrapped them like this. Over, under, over. ...he never let anyone do his.");
            else SteveVoice.steve(steve, "Over, under, over. Thank you.");
            memory.setDirty();
            return true;
        }
        // Rana's locket. He doesn't take it: he opens it, and the roof comes back.
        if (stack.is(dev.leftbehind.registry.ModItems.KEEPSAKE_LOCKET)) {
            if (memory.journal.contains("mem_locket")) return say(steve, memory, r, time, "locket_again", "Keep it close. She'd want it with someone who's still here.");
            SteveVoice.steve(steve, "She kept it. All this time. ...That's the roof of the house. That's the four of us. I'm the one pointing at the wrong star.");
            Journal.unlock(level.getServer(), "mem_locket");
            Fx.memoryDust(steve, 20);
            memory.addSanity(8f);
            r.addTrust(4f);
            memory.setDirty();
            return true;
        }
        // An old rose, from where she left them. Every one brings back something good, once a day.
        if (stack.is(dev.leftbehind.registry.ModItems.OLD_ROSE) && memory.journal.contains("mem_rose")) {
            if (!memory.cooldown("old_rose_gift", time, 24000)) return say(steve, memory, r, time, "old_rose_again", "Keep that one. She'd want somebody to have it.");
            stack.shrink(1);
            String[] good = {
                    "She used to tuck one behind Black Steve's ear when he was asleep. He wore it all day. He pretended he didn't know.",
                    "The four of us on the roof of the house, counting stars wrong on purpose. She always said one more than you.",
                    "She planted these all the way to the pyramid so nobody would get lost. We ran the whole way, every time. Every time.",
                    "Beast Boy brought her a whole armful once. Roots and dirt and everything. She put them in the bed.",
                    "I remember her laughing. Not the words. Just that she was. ...that's enough."};
            int n = (int) memory.addCounter("old_roses_given", 1);
            SteveVoice.steve(steve, good[(n - 1) % good.length]);
            Fx.memoryDust(steve, 14);
            memory.addSanity(8f);
            r.addTrust(3f);
            memory.setDirty();
            return true;
        }
        if (Remnant.isRose(stack) || stack.is(dev.leftbehind.registry.ModItems.OLD_ROSE) || (stack.is(Items.POPPY) && memory.flag("seen_0"))) {
            if (!memory.journal.contains("mem_rose")) {
                stack.shrink(1);
                SteveVoice.steve(steve, "A rose. They were called roses. Rana put them on everything she wanted to keep. ...why did I forget that?");
                Journal.unlock(level.getServer(), "mem_rose");
                Progress.grant(player, "rose");
                Fx.memoryDust(steve, 20);
                memory.addSanity(6f);
                r.addTrust(6f);
                return true;
            }
        }
        if (stack.is(Items.ROTTEN_FLESH)) return say(steve, memory, r, time, "rotten", "No. I know what that used to be.");
        if (stack.has(DataComponents.FOOD)) {
            stack.shrink(1);
            steve.heal(6f);
            r.gifts++;
            r.addTrust(r.gifts <= 3 ? 8f : 2f);
            r.addAnger(-15f);
            memory.addSanity(3f);
            memory.setDirty();
            Progress.grant(player, "gift");
            level.playSound(null, steve.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.8f, 1.0f);
            Fx.particles(level, ParticleTypes.HEART, steve.getEyePosition().add(0, 0.5, 0), 3, 0.3, 0.02);
            if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
                memory.addSanity(15f);
                SteveVoice.steve(steve, "It's warm. I can feel it in the bits of me that are missing.");
            } else if (stack.is(Items.CAKE)) {
                SteveVoice.steve(steve, "Is it somebody's birthday? I don't have one. Can I have this one?");
            } else if (stack.is(Items.COOKIE)) {
                SteveVoice.steve(steve, "Small. Sweet. I'd forgotten sweet.");
            } else {
                SteveVoice.steve(steve, steve.getRandom(), "Thanks.", "For me? ...thank you.", "You're kind. People used to be kind.",
                        "I remember this taste. I don't remember where from.");
            }
            return true;
        }
        String id = Journal.readTag(stack);
        if ("journal".equals(id)) return say(steve, memory, r, time, "journal", "Keep writing it down. I forget, so you can't.");
        if (id != null) return say(steve, memory, r, time, "page", "That's not my handwriting. Someone else was watching me.");
        if (stack.is(ItemTags.BEDS)) {
            return say(steve, memory, r, time, "bed", "I don't sleep. I tried. When I close my eyes it all starts again from the beginning.");
        }
        if (stack.is(Items.MUSIC_DISC_13)) {
            memory.addSanity(-3f);
            return say(steve, memory, r, time, "disc13", "Turn it off. Please. That's what the dark sounds like from inside.");
        }
        if (stack.is(Items.MUSIC_DISC_11)) {
            memory.addSanity(-6f);
            return say(steve, memory, r, time, "disc11", "Where did you find that? Who was running? Who was RUNNING?");
        }
        if (stack.is(Items.MUSIC_DISC_CAT)) return say(steve, memory, r, time, "disc", "I like this one. It sounds like before.");
        if (stack.has(DataComponents.JUKEBOX_PLAYABLE)) return WitBook.say(steve, "item_disc_new", Manners.Why.NEED, 10);
        if (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE)) {
            return say(steve, memory, r, time, "fire", "Careful. I've seen what that does to a house.");
        }
        if (stack.is(Items.TNT)) {
            memory.addSanity(-2f);
            return say(steve, memory, r, time, "tnt", "No. No, no. Put it away. Nothing that goes off like that.");
        }
        if (stack.is(Items.COMPASS)) {
            return say(steve, memory, r, time, "compass", "It points to the middle. Zero and zero. Everything is counted from there. I don't go.");
        }
        if (stack.is(Items.CLOCK)) return say(steve, memory, r, time, "clock", "It says it's today. It always says it's today.");
        if (stack.is(Items.BRICKS) || stack.is(Items.BRICK)) {
            return say(steve, memory, r, time, "bricks", "They built with these. Big. Bigger than mountains. Nothing inside.");
        }
        if (stack.is(Items.MOSSY_COBBLESTONE)) return say(steve, memory, r, time, "mossy", "My floor was like that. Green, in the cracks.");
        if (stack.is(Items.OBSIDIAN)) return say(steve, memory, r, time, "obsidian", "The black stone. The walls in the middle were made of it.");
        if (stack.is(Items.GLASS)) return say(steve, memory, r, time, "glass", "There used to be pillars of this. You could see them from far away. They meant: here.");
        if (stack.is(Items.PAINTING)) return say(steve, memory, r, time, "painting", "Don't hang that. Sometimes the pictures change when you're not looking.");
        if (stack.is(ItemTags.SIGNS)) return say(steve, memory, r, time, "sign", "Don't write 'stop'. He already wrote that.");
        if (stack.is(Items.SPYGLASS)) return say(steve, memory, r, time, "spyglass", "Don't look for him with that. It works both ways.");
        if (stack.is(Items.TORCH) || stack.is(Items.LANTERN)) return say(steve, memory, r, time, "torch", "Light. Good. Put them everywhere.");
        if (stack.is(Items.DIAMOND)) return say(steve, memory, r, time, "diamond", "Shiny. People used to do terrible things for those.");
        if (stack.is(ItemTags.SWORDS)) return say(steve, memory, r, time, "sword", "You won't need that for me. ...will you?");
        if (stack.is(Items.TOTEM_OF_UNDYING)) return say(steve, memory, r, time, "totem", "I don't need one of those. That's the problem.");
        if (stack.is(Items.ENDER_PEARL) || stack.is(Items.ENDER_EYE)) {
            return say(steve, memory, r, time, "ender", "That's from somewhere that wasn't there yet, when I started.");
        }
        if (stack.is(Items.MILK_BUCKET)) return say(steve, memory, r, time, "milk", "It doesn't fix this. I tried.");
        if (stack.is(Items.CARVED_PUMPKIN) || stack.is(Items.LEATHER_HELMET)) {
            return say(steve, memory, r, time, "mask", "If you wear that, he still sees you.");
        }
        if (stack.is(Items.DIRT)) {
            if (r.trust >= 30f) Journal.unlock(level.getServer(), "mem_shelter");
            return say(steve, memory, r, time, "dirt", "Dirt is enough for one night. That's how I did my first one.");
        }
        if (stack.is(Items.OAK_SAPLING) || stack.is(ItemTags.SAPLINGS)) return say(steve, memory, r, time, "sapling", "You put them back? I didn't know you could put them back.");
        if (stack.is(Items.CRAFTING_TABLE)) return say(steve, memory, r, time, "table", "Everything starts with one of those. I remember that much.");
        if (stack.is(Items.WRITABLE_BOOK) || stack.is(Items.BOOK)) return say(steve, memory, r, time, "book", "Write down that I was here. In case.");
        if (stack.is(Items.MAP) || stack.is(Items.FILLED_MAP)) return say(steve, memory, r, time, "map", "It has edges. The world didn't use to have edges. Then it did. Then it didn't again.");
        if (stack.is(net.minecraft.tags.BlockItemTags.SMALL_FLOWERS.item())) {
            if (memory.cooldown("flower_" + player.getUUID(), time, 2400)) r.addTrust(3f);
            return say(steve, memory, r, time, "flower", "For me? I'll... hold it. I'm not sure where to put it.");
        }
        return false;
    }

    private static boolean say(OriginalSteve steve, SteveMemory memory, Relationship r, long time, String key, String line) {
        if (!memory.cooldown("item_" + key, time, 200)) return false;
        if (r.firstTime("item_" + key)) r.addTrust(1f);
        steve.getNavigation().stop();
        // You've shown him this one before, and he has told you.
        if (!Manners.said(memory, line)) SteveVoice.steve(steve, line);
        else if (!WitBook.say(steve, "item_again", Manners.Why.NEED, 240)) Manners.gesture(steve, "nod");
        memory.setDirty();
        return true;
    }

    // ---- chat -----------------------------------------------------------------------

    private static boolean has(String text, String... words) {
        for (String word : words) if (text.contains(word)) return true;
        return false;
    }
}
