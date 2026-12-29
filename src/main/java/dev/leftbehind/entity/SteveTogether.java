package dev.leftbehind.entity;

import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.Manners;
import dev.leftbehind.story.Reactions;
import dev.leftbehind.story.StoryLog;
import dev.leftbehind.story.SteveVoice;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Things he starts with you, not just near you. He comes and gets you to show you something he found (his house, ore
 * in a wall, a baby animal, a view), asks you to play hide and seek, sits with you while the sun goes down, and looks
 * out for you: food when you're hurt or hungry, torches when it's dark and you have none.
 */
public final class SteveTogether {
    private final OriginalSteve steve;
    private final SteveWork work;
    private final SteveChores chores;
    /** "Want to play?": who he asked, and until when the question stands. */
    private @Nullable UUID offerTo;
    private long offerUntil;
    private boolean crouched;
    private boolean sat;
    private int nextIdle = 600;

    SteveTogether(OriginalSteve steve, SteveWork work, SteveChores chores) {
        this.steve = steve;
        this.work = work;
        this.chores = chores;
    }

    /** In the middle of something with you: asking to play, hiding, a sunset, showing you something. */
    public boolean busy() {
        String job = work.jobName();
        return job != null && (job.equals("hide") || job.equals("sunset") || job.equals("fire") || job.equals("asking to play") || job.startsWith("show "));
    }

    public boolean hiding() {
        return "hide".equals(work.jobName());
    }

    public boolean sitting() {
        return sat && ("sunset".equals(work.jobName()) || "fire".equals(work.jobName()));
    }

    public boolean offered(UUID player, long now) {
        return offerTo != null && offerTo.equals(player) && now < offerUntil;
    }

    /** Called by the chores loop. Looking out for you comes first; the rest now and then, when he's free. */
    SteveWork.@Nullable Job choose(ServerLevel level, SteveMemory memory, ServerPlayer you, boolean idle) {
        if (crouched && !hiding()) stand();
        if (!willing(level, memory, you)) return null;
        SteveWork.Job help = lookOut(level, memory, you);
        if (help != null) return help;
        if (!idle || steve.tickCount < nextIdle || dev.leftbehind.story.Order.live(level)) return null;
        nextIdle = steve.tickCount + 400 + steve.getRandom().nextInt(400);
        SteveWork.Job job = sunset(level, memory, you, false);
        if (job == null) job = fire(level, memory, you);
        if (job == null) job = askToPlay(level, memory, you);
        if (job == null) job = comeSee(level, memory, you, false);
        return job;
    }

    /** Only the looking out: food when you're hurt, torches in the dark. For when you're busy and he's just with you. */
    SteveWork.@Nullable Job lookOutNow(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        return willing(level, memory, you) ? lookOut(level, memory, you) : null;
    }

    private boolean willing(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        return !dev.leftbehind.dream.Aftermath.withdrawn() && !dev.leftbehind.dream.Crossing.dreaming(level) && !memory.mood().inEpisode()
                && !memory.relationship(you.getUUID()).stage().atLeast(AngerStage.PROVOCATION) && you.isAlive() && !you.isSpectator()
                && steve.distanceToSqr(you) < 32 * 32;
    }

    // ---- looking out for you -------------------------------------------------------------------

    /** Once a second: you're badly hurt and he has food. He doesn't finish his sentence first. */
    public void hurry(ServerLevel level, SteveMemory memory) {
        for (ServerPlayer you : level.players()) {
            if (you.getHealth() > 8f || you.getAbilities().instabuild || !willing(level, memory, you)) continue;
            if (level.getGameTime() < memory.counter("cd_look_hurt_" + you.getUUID()) || work.count(FOOD) == 0) continue;
            steve.stopTalking();
            work.hurry();
            return;
        }
    }

    private static final Predicate<ItemStack> FOOD = s -> s.has(DataComponents.FOOD) && !SteveGear.sickening(s);

    private SteveWork.@Nullable Job lookOut(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        if (you.getAbilities().instabuild) return null;
        long now = level.getGameTime();
        String id = you.getUUID().toString();
        Predicate<ItemStack> what;
        int n;
        String[] lines;
        if (you.getHealth() <= 8f && work.count(FOOD) > 0 && memory.cooldown("look_hurt_" + id, now, 1200)) {
            what = FOOD;
            n = 2;
            lines = new String[] {"You're hurt. Here. Eat something. Please.", "You're bleeding. Eat. I'll watch for you.",
                    "Don't do that to me. Here. Eat this."};
        } else if (you.getFoodData().getFoodLevel() <= 6 && work.count(FOOD) > 0 && memory.cooldown("look_hungry_" + id, now, 2400)) {
            what = FOOD;
            n = 3;
            lines = new String[] {"You're hungry. I can tell. Here.", "Eat. You get slow when you're hungry. I noticed."};
        } else if (level.isDarkOutside() && carried(you, Items.TORCH) == 0 && work.count(Items.TORCH) >= 6
                && memory.cooldown("look_torch_" + id, now, 6000)) {
            what = s -> s.is(Items.TORCH);
            n = 4;
            lines = new String[] {"You don't have any torches. Take these. Don't walk around in the dark.",
                    "Here. Torches. The dark out here isn't empty."};
        } else {
            return null;
        }
        return work.new Task("look out", null, 400, (l, m, t) -> {
            if (!you.isAlive() || you.level() != l) return true;
            if (steve.distanceToSqr(you) > 2.6 * 2.6) {
                t.walk(you.blockPosition(), 2.0, 1.25);
                return false;
            }
            for (ItemStack s : work.take(what, n)) chores.toss(l, you, s);
            Reactions.tell(steve, "look_out", 900, lines);
            m.relationship(you.getUUID()).addTrust(0.5f);
            m.addCounter("looked_out", 1);
            return true;
        });
    }

    private static int carried(ServerPlayer player, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    // ---- "come see" ------------------------------------------------------------------------------

    /** "Show me something." False if he has nothing to show. */
    public boolean showNow(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        SteveWork.Job show = comeSee(level, memory, you, true);
        if (show == null) return false;
        steve.orderNothing();
        work.now(show);
        return true;
    }

    /** "Sit with me." */
    public void sitNow(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        steve.orderNothing();
        work.now(sunset(level, memory, you, true));
    }

    private record Sight(String key, BlockPos at, Supplier<Vec3> look, String invite, String line) {}

    /** He found something and wants you to see it. Asked for ("show me something"), he looks harder and says so if there's nothing. */
    SteveWork.@Nullable Job comeSee(ServerLevel level, SteveMemory memory, ServerPlayer you, boolean asked) {
        long now = level.getGameTime();
        if (!asked && (memory.trust(you.getUUID()) < 25f || memory.counter("steve_age") < 20 * 60 * 5 || !Manners.free(steve)
                || !memory.cooldown("come_see", now, 20 * 60 * 18))) return null;
        Sight sight = sight(level, memory, you, asked);
        if (sight == null) {
            if (!asked) memory.setCounter("cd_come_see", now + 1200);
            return null;
        }
        int[] lag = {0};
        return work.new Task("show " + sight.key(), sight.at(), 20 * 150, (l, m, t) -> {
            if (!you.isAlive() || you.level() != l) return true;
            double away = steve.distanceToSqr(you);
            switch (t.stage) {
                case 0 -> {
                    // He comes and gets you first.
                    if (away > 3.5 * 3.5) {
                        t.walk(you.blockPosition(), 3.0, 1.1);
                        return false;
                    }
                    steve.getNavigation().stop();
                    steve.getLookControl().setLookAt(you);
                    if (!asked) Manners.spoke(steve, Manners.Why.REMARK);
                    SteveVoice.steve(steve, sight.invite());
                    t.stage = 1;
                    t.counter = 0;
                    return false;
                }
                case 1 -> {
                    if (t.counter++ < 40) {
                        steve.getLookControl().setLookAt(you);
                        return false;
                    }
                    // He leads. If you fall behind he stops and waits for you, and calls now and then.
                    if (away > 11 * 11) {
                        steve.getNavigation().stop();
                        steve.getLookControl().setLookAt(you);
                        lag[0]++;
                        if (lag[0] % 240 == 120) SteveVoice.steve(steve, steve.getRandom(), "This way. Come on.", "Over here.", "It's not far. Come on.");
                        if (lag[0] > 20 * 40) {
                            SteveVoice.steve(steve, steve.getRandom(), "Never mind. It'll still be there.", "Okay. Another time, then.");
                            return true;
                        }
                        return false;
                    }
                    lag[0] = 0;
                    if (!t.walk(sight.at(), 2.5, 0.85)) return false;
                    t.stage = 2;
                    t.counter = 0;
                    return false;
                }
                case 2 -> {
                    steve.getNavigation().stop();
                    Vec3 look = sight.look().get();
                    if (away > 5.5 * 5.5) {
                        steve.getLookControl().setLookAt(you);
                        if (++t.counter > 20 * 45) {
                            SteveVoice.steve(steve, "You didn't come. That's okay. I'll remember where it is.");
                            return true;
                        }
                        return false;
                    }
                    steve.getLookControl().setLookAt(look.x, look.y, look.z);
                    SteveVoice.steve(steve, sight.line());
                    m.relationship(you.getUUID()).addTrust(1f);
                    m.addCounter("shown", 1);
                    m.setFlag("shown_" + sight.key());
                    StoryLog.beat(l.getServer(), you, "shown_" + sight.key());
                    t.stage = 3;
                    t.counter = 0;
                    return false;
                }
                default -> {
                    Vec3 look = sight.look().get();
                    steve.getLookControl().setLookAt(look.x, look.y, look.z);
                    return ++t.counter > 80;
                }
            }
        });
    }

    private @Nullable Sight sight(ServerLevel level, SteveMemory memory, ServerPlayer you, boolean asked) {
        BlockPos feet = steve.blockPosition();
        RandomSource random = steve.getRandom();
        // His house, the first time.
        BlockPos home = SteveHome.door(level, memory);
        if (SteveHome.built(memory) && home != null && !memory.flag("shown_house") && home.distSqr(you.blockPosition()) > 12 * 12
                && home.distSqr(feet) < 64 * 64) {
            BlockPos step = SteveHome.doorstep(level, memory);
            BlockPos at = step == null ? home : step;
            return new Sight("house", at, () -> Vec3.atCenterOf(home).add(0, 0.5, 0), "Come with me. I want to show you my house.",
                    "This is it. My house. I made it myself. ...You can come in. Any time. I mean it.");
        }
        // Ore showing in a wall.
        BlockPos ore = null;
        double best = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-14, -6, -14), feet.offset(14, 6, 14))) {
            BlockState st = level.getBlockState(p);
            if (!(st.is(SteveWork.DIAMOND) || st.is(SteveWork.EMERALD) || st.is(SteveWork.GOLD) || st.is(SteveWork.IRON))) continue;
            double d = p.distSqr(feet);
            if (d < best && p.distSqr(you.blockPosition()) > 6 * 6 && SteveWork.exposed(level, p) && Reach.sees(level, steve, p, 24)) {
                ore = p.immutable();
                best = d;
            }
        }
        if (ore != null) {
            BlockPos at = ore;
            BlockState st = level.getBlockState(ore);
            String line = st.is(SteveWork.DIAMOND) ? "Look. There, in the stone. Diamonds. I didn't take them. I wanted you to see them first."
                    : st.is(SteveWork.GOLD) ? "Look. There, in the stone. Gold. I didn't take it. I wanted you to see it first."
                    : st.is(SteveWork.EMERALD) ? "Look. There, in the stone. Green. I don't know what it is. It's pretty. It's yours."
                    : "Look. There, in the stone. Iron. I didn't take it. I wanted you to see it first.";
            return new Sight("ore", at, () -> Vec3.atCenterOf(at), "Come here. Quick. I found something.", line);
        }
        // A baby animal.
        Animal baby = null;
        for (Animal a : level.getEntitiesOfClass(Animal.class, new AABB(feet).inflate(24, 6, 24), a -> a.isBaby() && a.isAlive())) {
            if (a.distanceToSqr(you) > 8 * 8 && (baby == null || a.distanceToSqr(steve) < baby.distanceToSqr(steve))) baby = a;
        }
        if (baby != null && (asked || !memory.flag("shown_baby") || random.nextInt(3) == 0)) {
            Animal b = baby;
            return new Sight("baby", b.blockPosition(), () -> b.isAlive() ? b.position().add(0, 0.4, 0) : Vec3.atCenterOf(steve.blockPosition()),
                    "Come look at this. Quietly.",
                    pick(random, "A little one. It stays right next to its mother. ...I think I had someone like that once. I can't see their face.",
                            "Look how small it is. It doesn't know anything yet. Nothing's happened to it yet."));
        }
        // A view.
        BlockPos top = null;
        for (int i = 0; i < 40; i++) {
            int x = feet.getX() + random.nextInt(41) - 20;
            int z = feet.getZ() + random.nextInt(41) - 20;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos p = new BlockPos(x, y, z);
            if (y >= you.getBlockY() + 7 && (top == null || y > top.getY()) && standable(level, p) && natural(level.getBlockState(p.below()))) top = p;
        }
        if (top != null) {
            BlockPos at = top;
            return new Sight("view", at, () -> Vec3.atCenterOf(at).add(steve.getLookAngle().x * 20, 0, steve.getLookAngle().z * 20),
                    "Come up here with me. I want to show you something.",
                    pick(random, "Look. You can see so far from up here. ...It all looks so empty. Like everyone left at the same time.",
                            "Up here you can see where everything is. Your house. My house. The dark bits, too."));
        }
        return null;
    }

    // ---- hide and seek -----------------------------------------------------------------------------

    private SteveWork.@Nullable Job askToPlay(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        long now = level.getGameTime();
        // Once a day at most, and when you've ignored him or said no, not again for days.
        if (!level.isBrightOutside() || memory.trust(you.getUUID()) < 45f || steve.distanceToSqr(you) > 16 * 16
                || memory.counter("steve_age") < 20 * 60 * 10 || !Manners.free(steve)
                || !memory.cooldown("play_offer", now, 20 * 60 * 30)) return null;
        return work.new Task("asking to play", null, 20 * 40, (l, m, t) -> {
            if (!you.isAlive()) return true;
            if (t.stage == 0) {
                if (steve.distanceToSqr(you) > 3.5 * 3.5) {
                    t.walk(you.blockPosition(), 3.0, 1.0);
                    return false;
                }
                steve.getNavigation().stop();
                steve.getLookControl().setLookAt(you);
                offerTo = you.getUUID();
                offerUntil = l.getGameTime() + 20 * 30;
                Manners.spoke(steve, Manners.Why.REMARK);
                SteveVoice.steve(steve, steve.getRandom(), "Do you want to play something? Hide and seek. I hide, you find me. Say yes.",
                        "Can we play a game? Just one. I'll hide. You look. Yes?");
                t.stage = 1;
                return false;
            }
            steve.getLookControl().setLookAt(you);
            if (offerTo == null) return true;
            if (l.getGameTime() >= offerUntil) {
                offerTo = null;
                m.setCounter("cd_play_offer", l.getGameTime() + 20 * 60 * 80);
                Manners.gesture(steve, "shrug");
                return true;
            }
            return false;
        });
    }

    /** No to "want to play?". */
    public void decline() {
        offerTo = null;
        if (steve.memory() != null) steve.memory().setCounter("cd_play_offer", steve.level().getGameTime() + 20 * 60 * 80);
        SteveVoice.steve(steve, steve.getRandom(), "Oh. Okay. Maybe later.", "That's alright. I'll ask again some other time.");
    }

    /** Yes to "want to play?", or "let's play hide and seek". Returns false (and says why) if he can't now. */
    public boolean play(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        offerTo = null;
        if (!willing(level, memory, you) || work.chores().build().building() || work.goals().trip() != null) {
            SteveVoice.steve(steve, "Not now. I can't right now. Later?");
            return false;
        }
        if (level.isDarkOutside()) {
            SteveVoice.steve(steve, "Not in the dark. I don't want to be the only one hiding out there.");
            return false;
        }
        BlockPos spot = hidingSpot(level, you);
        if (spot == null) {
            SteveVoice.steve(steve, "There's nowhere to hide around here. Let's find some trees first.");
            return false;
        }
        steve.orderNothing();
        SteveVoice.steve(steve, steve.getRandom(), "Okay! Close your eyes. Count to twenty. No peeking.",
                "Yes! Okay. Count to twenty. Slowly. I'll know if you don't.");
        you.sendOverlayMessage(Component.literal("Steve is hiding. Count to twenty, then go and find him.").withStyle(ChatFormatting.GRAY));
        work.now(hide(memory, you, spot));
        return true;
    }

    private SteveWork.Task hide(SteveMemory memory, ServerPlayer you, BlockPos spot) {
        return work.new Task("hide", spot, 20 * 60 * 5, (l, m, t) -> {
            if (!you.isAlive() || you.level() != l) {
                stand();
                return true;
            }
            double away = steve.distanceToSqr(you);
            switch (t.stage) {
                case 0 -> {
                    // Running off to hide. If he can't get there in time, he hides where he is.
                    if (!t.walk(spot, 1.0, 1.3) && t.ticks() < 20 * 40) return false;
                    steve.getNavigation().stop();
                    steve.setPose(Pose.CROUCHING);
                    crouched = true;
                    t.stage = 1;
                    t.counter = 0;
                    dev.leftbehind.LeftBehind.LOGGER.info("Steve hides at {}, {} blocks from you", steve.blockPosition().toShortString(),
                            Math.round(Math.sqrt(steve.distanceToSqr(you))));
                    return false;
                }
                case 1 -> {
                    steve.getNavigation().stop();
                    if (steve.getPose() != Pose.CROUCHING) steve.setPose(Pose.CROUCHING);
                    t.counter++;
                    boolean seen = away < 3 * 3 || away < 14 * 14 && you.hasLineOfSight(steve) && lookingAt(you);
                    if (seen) {
                        stand();
                        steve.getLookControl().setLookAt(you);
                        SteveVoice.steve(steve, steve.getRandom(), "Found me! ...You're good at this.", "Ah! You found me. I was so sure that was a good spot.",
                                "Okay, okay. Found me. Your turn next time.");
                        m.relationship(you.getUUID()).addTrust(2f);
                        m.addCounter("hide_games", 1);
                        StoryLog.beat(l.getServer(), you, "hide_and_seek");
                        // Later on, he wasn't the only one hiding.
                        t.stage = m.act() >= 2 && steve.getRandom().nextInt(3) == 0 ? 3 : 4;
                        t.counter = 0;
                        return false;
                    }
                    if (t.counter > 20 * 150) {
                        stand();
                        SteveVoice.steve(steve, steve.getRandom(), "I'm over here! Do you give up?", "Here! I'm here! You didn't even come close.");
                        t.stage = 2;
                        t.counter = 0;
                    }
                    return false;
                }
                case 2 -> {
                    if (away > 3 * 3 && t.counter++ < 20 * 40) {
                        t.walk(you.blockPosition(), 2.5, 1.0);
                        return false;
                    }
                    SteveVoice.steve(steve, steve.getRandom(), "You'll get me next time.", "That was fun. Was it fun? I think it was fun.");
                    return true;
                }
                case 3 -> {
                    steve.getLookControl().setLookAt(you);
                    if (t.counter++ == 60) {
                        Fx.soundTo(you, Fx.behind(you, 7.0), ModSounds.STALK_STEP, SoundSource.HOSTILE, 0.8f, 0.9f);
                    }
                    if (t.counter < 110) return false;
                    SteveVoice.steve(steve, steve.getRandom(), "...Who were you talking to? While I was hiding. I heard two of you.",
                            "Did you see the other one? Someone was hiding behind you the whole time. ...I thought it was a game.");
                    return true;
                }
                default -> {
                    steve.getLookControl().setLookAt(you);
                    return t.counter++ > 40;
                }
            }
        });
    }

    private void stand() {
        crouched = false;
        if (steve.getPose() == Pose.CROUCHING) steve.setPose(Pose.STANDING);
    }

    private boolean lookingAt(ServerPlayer you) {
        Vec3 to = steve.position().add(0, 0.8, 0).subtract(you.getEyePosition()).normalize();
        return you.getViewVector(1f).dot(to) > 0.93;
    }

    /** A place 10 to 26 blocks from you that you can't see from where you stand. */
    private @Nullable BlockPos hidingSpot(ServerLevel level, ServerPlayer you) {
        RandomSource random = steve.getRandom();
        Vec3 eye = you.getEyePosition();
        for (int i = 0; i < 120; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            int d = 10 + random.nextInt(17);
            int x = you.getBlockX() + (int) Math.round(Math.cos(a) * d);
            int z = you.getBlockZ() + (int) Math.round(Math.sin(a) * d);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos feet = new BlockPos(x, y, z);
            if (Math.abs(y - you.getBlockY()) > 5 || !standable(level, feet)) continue;
            Vec3 base = Vec3.atBottomCenterOf(feet);
            if (visible(level, eye, base.add(0, 1.2, 0), you) || visible(level, eye, base.add(0, 0.4, 0), you)) continue;
            return feet;
        }
        return null;
    }

    private static boolean visible(ServerLevel level, Vec3 from, Vec3 to, ServerPlayer you) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, you)).getType() == HitResult.Type.MISS;
    }

    /** A hill, not something somebody built. */
    private static boolean natural(BlockState st) {
        // Grass isn't in the "dirt" tag any more: "substrate" is the one with grass, podzol, moss and mud.
        return st.is(BlockTags.SUBSTRATE_OVERWORLD) || st.is(BlockTags.DIRT) || st.is(BlockTags.SAND) || st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(BlockTags.TERRACOTTA)
                || st.is(Blocks.SNOW_BLOCK) || st.is(Blocks.GRAVEL);
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        BlockState below = level.getBlockState(feet.below());
        return below.isSolidRender() && !below.is(Blocks.MAGMA_BLOCK) && level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()
                && !level.getFluidState(feet).is(FluidTags.WATER) && !level.getFluidState(feet).is(FluidTags.LAVA);
    }

    // ---- the sun going down ------------------------------------------------------------------------

    /** At dusk he asks you to sit with him for a minute. Asked ("sit with me"), he does it any time. */
    SteveWork.@Nullable Job sunset(ServerLevel level, SteveMemory memory, ServerPlayer you, boolean asked) {
        long clock = level.getOverworldClockTime() % 24000;
        if (!asked && (clock < 11600 || clock > 12600 || level.isRaining() || memory.trust(you.getUUID()) < 20f
                || steve.distanceToSqr(you) > 20 * 20 || !memory.cooldown("sunset", level.getGameTime(), 20000))) return null;
        boolean dusk = clock >= 11600 && clock <= 12800;
        return work.new Task("sunset", null, 20 * 90, (l, m, t) -> {
            if (!you.isAlive() || you.level() != l) return true;
            double away = steve.distanceToSqr(you);
            if (t.stage == 0) {
                if (away > 2.5 * 2.5 && t.ticks() < 20 * 30) {
                    t.walk(you.blockPosition(), 2.0, 1.0);
                    return false;
                }
                steve.getNavigation().stop();
                steve.getLookControl().setLookAt(you);
                // The first time he says what he's sitting down for. Later you know.
                if (asked) SteveVoice.steve(steve, dusk ? "Okay. Just for a minute. It's nearly gone." : "Sure. Just for a minute.");
                else if (!Manners.said(m, "Sit with me a minute. The sun's going down.")) Reactions.tell(steve, "sit", 5, "Sit with me a minute. The sun's going down.");
                sat = true;
                t.stage = 1;
                t.counter = 0;
                return false;
            }
            steve.getNavigation().stop();
            steve.setState(OriginalSteve.STATE_SIT);
            // The sun goes down in the west.
            steve.getLookControl().setLookAt(steve.getX() - 30, steve.getEyeY() + 3, steve.getZ());
            t.counter++;
            if (away > 10 * 10) {
                sat = false;
                if (asked) SteveVoice.steve(steve, steve.getRandom(), "Okay. Another time.", "Oh. Okay. I'll just sit a bit more, then.");
                return true;
            }
            if (t.counter == 20 * 10) {
                // One thought for each of the first evenings. After that he just sits.
                long evening = m.addCounter("sunsets", 1) - 1;
                if (evening < SUNSET.length) SteveVoice.steve(steve, SUNSET[(int) evening]);
                m.relationship(you.getUUID()).addTrust(1f);
                StoryLog.beat(l.getServer(), you, "sunset");
            }
            if (t.counter > 20 * 30) {
                sat = false;
                Reactions.remark(steve, "sat", 5, l.isDarkOutside() ? "Okay. Night now. Let's stay close." : "Thank you. For sitting.");
                return true;
            }
            return false;
        });
    }

    private static final String[] SUNSET = {
        "Rana used to count the colours. She always got to seven. I only ever see four.",
        "When it gets dark I forget a little. Not much. A little. So I look hard now, before it goes.",
        "This part is the best part. The sky doesn't know what it wants to be.",
        "There was a time the sun didn't go down at all. I think. Or I just never looked.",
        "Thank you for stopping. Nobody stops. Everybody's always going somewhere.",
        "He doesn't like this part. Herobrine. Too much light at the edges. That's why I like it.",
    };

    // ---- a night without a house -------------------------------------------------------------------

    /**
     * Dark, you're staying put, and he has no house to go to: he makes a fire near you and sits by it. He gets the wood and
     * the coal for it himself. The same fire all night, and the next one if it's still there.
     */
    private SteveWork.@Nullable Job fire(ServerLevel level, SteveMemory memory, ServerPlayer you) {
        long clock = level.getOverworldClockTime() % 24000;
        long now = level.getGameTime();
        if (clock < 12800 || clock > 22800 || level.isRaining() || you.isSleeping() || memory.trust(you.getUUID()) < 10f) return null;
        BlockPos house = SteveHome.built(memory) ? SteveHome.center(memory) : null;
        if (house != null && house.distSqr(steve.blockPosition()) < 64 * 64) return null;
        if (Company.settledFor(you) < 20 * 20 || !outside(level, you.blockPosition()) || steve.distanceToSqr(you) > 24 * 24) return null;
        if (now < fireRest) return null;
        BlockPos lit = hisFire(level, you);
        if (lit == null) {
            if (!StoryDirector.griefingAllowed(level)) return null;
            if (work.count(Items.CAMPFIRE) == 0) {
                SteveWork.Job make = work.prepareFor(level, memory, Items.CAMPFIRE, you);
                if (make == null) fireRest = now + 1200; // no wood, or no coal: not tonight, or not yet
                else nextIdle = steve.tickCount + 20; // and then the next step of it, not in half a minute
                return make;
            }
            lit = fireSpot(level, you);
            dev.leftbehind.LeftBehind.LOGGER.info("Steve wants a fire for the night near {}: {}", you.blockPosition().toShortString(), lit == null ? "no open ground" : lit.toShortString());
            if (lit == null) {
                fireRest = now + 1200;
                return null;
            }
        }
        final BlockPos at = lit;
        fireRest = now + 20 * 150;
        return work.new Task("fire", at, 20 * 120, (l, m, t) -> {
            if (!you.isAlive() || you.level() != l) return doneSitting(l);
            if (t.stage == 0) {
                if (!t.hands(at, 2.6, 1.0)) return t.ticks() > 20 * 20;
                steve.getLookControl().setLookAt(Vec3.atCenterOf(at));
                BlockState there = l.getBlockState(at);
                if (!there.is(Blocks.CAMPFIRE)) {
                    if (work.count(Items.CAMPFIRE) == 0 || !there.canBeReplaced()
                            || !l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(at)).isEmpty()) return true;
                    BlockState camp = Blocks.CAMPFIRE.defaultBlockState();
                    steve.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CAMPFIRE));
                    l.setBlock(at, camp, 3);
                    l.playSound(null, at, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1f, 0.9f);
                    steve.swingArm();
                    work.take(x -> x.is(Items.CAMPFIRE), 1);
                    m.setFlag("steve_fire");
                    m.setCounter("fire_x", at.getX());
                    m.setCounter("fire_y", at.getY());
                    m.setCounter("fire_z", at.getZ());
                    Reactions.remark(steve, "fire_made", 5, "There. A fire. Come and sit, it's warm.",
                            "It's too dark to do anything else. So, a fire.");
                    m.addCounter("fires", 1);
                    m.relationship(you.getUUID()).addTrust(1f);
                    StoryLog.beat(l.getServer(), you, "night_fire");
                } else if (!there.getValue(net.minecraft.world.level.block.CampfireBlock.LIT)) {
                    l.setBlock(at, there.setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true), 3);
                    l.playSound(null, at, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1f, 0.9f);
                    steve.swingArm();
                }
                steve.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                sat = true;
                t.stage = 1;
                t.counter = 0;
                return false;
            }
            steve.getNavigation().stop();
            steve.setState(OriginalSteve.STATE_SIT);
            t.counter++;
            // Mostly the fire. Now and then you.
            if (t.counter % 240 < 200) steve.getLookControl().setLookAt(at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5);
            else steve.getLookControl().setLookAt(you);
            if (!l.getBlockState(at).is(Blocks.CAMPFIRE)) return doneSitting(l);
            if (steve.distanceToSqr(you) > 16 * 16) {
                Reactions.remark(steve, "leaving_fire", 1200, "Wait. I'm coming with you.", "You're leaving? Hold on. Not without me.");
                return doneSitting(l);
            }
            long time = l.getOverworldClockTime() % 24000;
            if (time > 23000 || time < 12000) {
                Reactions.remark(steve, "fire_morning", 5, "It's getting light. We made it.", "Morning. That was a good fire.");
                return doneSitting(l);
            }
            if (t.counter == 20 * 12 && m.cooldown("fire_talk", l.getGameTime(), 20 * 100)) {
                long n = m.counter("fire_lines");
                m.addCounter("fire_lines", 1);
                SteveVoice.steve(steve, n % 3 == 1 && !SteveHome.built(m) ? NO_HOUSE[(int) (n / 3 % NO_HOUSE.length)] : FIRE[(int) (n % FIRE.length)]);
            }
            if (t.counter > 20 * 90) return doneSitting(l);
            return false;
        });
    }

    /** Not before this (game time): he sits a while, gets up to look around, and sits down again. */
    private long fireRest;

    private boolean doneSitting(ServerLevel level) {
        sat = false;
        if (!level.isDarkOutside()) fireRest = level.getGameTime() + 2400;
        else fireRest = level.getGameTime() + 300;
        return true;
    }

    /** The fire he made, if it's still there and near you, or one you made. */
    private @Nullable BlockPos hisFire(ServerLevel level, ServerPlayer you) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        if (memory.flag("steve_fire")) {
            BlockPos at = new BlockPos((int) memory.counter("fire_x"), (int) memory.counter("fire_y"), (int) memory.counter("fire_z"));
            if (at.distSqr(you.blockPosition()) < 14 * 14 && level.isLoaded(at) && level.getBlockState(at).is(Blocks.CAMPFIRE)) return at;
        }
        // Or yours. He did ask if he could sit by it.
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(you.blockPosition().offset(-9, -3, -9), you.blockPosition().offset(9, 3, 9))) {
            BlockState st = level.getBlockState(p);
            if (!st.is(Blocks.CAMPFIRE) || !st.getValue(net.minecraft.world.level.block.CampfireBlock.LIT)) continue;
            if (best == null || p.distSqr(you.blockPosition()) < best.distSqr(you.blockPosition())) best = p.immutable();
        }
        return best;
    }

    /** Nothing over your head but leaves: under a tree is still outside. */
    private static boolean outside(ServerLevel level, BlockPos feet) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, feet.getX(), feet.getZ()) <= feet.getY() + 1;
    }

    /** Open ground a few steps from you, or a bit further on a steep hill: flat enough to sit around, and nothing of yours in the way. */
    private @Nullable BlockPos fireSpot(ServerLevel level, ServerPlayer you) {
        // You're up in a tree for the night: the fire goes under it.
        int ground = SteveMoves.grown(level, you.blockPosition().below()) ? dev.leftbehind.story.Places.groundY(level, you.getBlockX(), you.getBlockZ()) : you.getBlockY();
        for (int r = 3; r <= 12; r++) {
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8 + you.getYRot() * Math.PI / 180 + Math.PI / 2;
                int x = you.getBlockX() + (int) Math.round(Math.cos(a) * r);
                int z = you.getBlockZ() + (int) Math.round(Math.sin(a) * r);
                BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                BlockState over = level.getBlockState(at.above(2));
                if (Math.abs(at.getY() - ground) > (r <= 7 ? 3 : 5) || !over.isAir() && !over.is(net.minecraft.tags.BlockTags.LEAVES)
                        || !level.getBlockState(at.above()).canBeReplaced() || !natural(level.getBlockState(at.below()))) continue;
                BlockState in = level.getBlockState(at);
                if (!in.isAir() && !in.canBeReplaced() || !in.getFluidState().isEmpty()) continue;
                int sides = 0;
                boolean near = false;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (standable(level, at.relative(d, 2)) || standable(level, at.relative(d))) sides++;
                }
                for (BlockPos p : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 3, 2))) near |= dev.leftbehind.story.Places.made(level.getBlockState(p));
                if (sides >= 2 && !near) return at;
            }
        }
        return null;
    }

    private static final String[] FIRE = {
        "I used to sit like this with somebody. I remember the fire. I don't remember who.",
        "You can sleep, if you want. I'll keep it going.",
        "He doesn't come close when there's a fire. Not usually.",
        "Did you hear that? ...it's just the wood. I think it's just the wood.",
        "Rana could get one going in the rain. I never saw how she did it.",
        "It's funny. I'm not even cold. I just like looking at it.",
    };

    private static final String[] NO_HOUSE = {
        "I need a house. Four walls and a door you can close. I'll look again tomorrow.",
        "One day I'll have a proper house, and we won't have to sit out here.",
    };

    private static String pick(RandomSource random, String... lines) {
        return lines[random.nextInt(lines.length)];
    }
}
