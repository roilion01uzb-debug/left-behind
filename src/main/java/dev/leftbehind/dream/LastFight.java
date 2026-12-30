package dev.leftbehind.dream;

import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Duel;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Score;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.StoryLog;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * You stood with Steve at the middle, and Herobrine won't have it.
 *
 * <p><b>First he has everything.</b> His commands, his stare, and nothing hurts him. But he took all that from Steve, and
 * what's left of it is in the four pieces of the old world around you: the house, the tree, the bridge and the roses.
 * Reach each of them and stay a moment, and the one it belonged to tells Steve what he used to be able to do.
 *
 * <p><b>Then Steve remembers</b>, and writes one thing: he takes Herobrine's commands away from him, for good.
 *
 * <p><b>Then he's a player</b>, only better at it than anyone (see {@link Duel}), and you beat him together.
 *
 * <p>You can't lose the world here. If you go down, Steve gets you up again, and it costs you: a piece of what he had
 * remembered, or some of what you had taken off Herobrine.
 */
public final class LastFight {
    private LastFight() {}

    private enum Stage { NONE, REMEMBER, POWER, DUEL, BEATEN }

    /** A piece of the old world, whose it was, and where to stand. (The places are {@link Finale}'s fragments.) */
    public enum Piece {
        ROSES("The roses", 15, 14, Script.WORD_ROSES),
        HOUSE("The house", 21, 11, Script.WORD_HOUSE),
        TREE("The tree", 10, 20, Script.WORD_TREE),
        BRIDGE("The bridge", 23, 20, Script.WORD_BRIDGE);

        final String title;
        final int x;
        final int z;
        final Script.Line word;

        Piece(String title, int x, int z, Script.Line word) {
            this.title = title;
            this.x = x;
            this.z = z;
            this.word = word;
        }

        public Vec3 at() {
            return new Vec3(x + 0.5, Math.max(DreamWorld.SEA + 1, DreamWorld.height(x, z)) + 1, z + 0.5);
        }
    }

    /** How long you have to stay at one, in ticks. Longer for someone you never set free: he has to find it by himself. */
    private static final int STAY = 100;
    private static final int STAY_ALONE = 160;
    private static final double NEAR = 3.2;

    private static Stage stage = Stage.NONE;
    private static final Map<Piece, Integer> PROGRESS = new EnumMap<>(Piece.class);
    private static final List<Piece> FOUND = new ArrayList<>();
    private static final Map<UUID, Integer> DOWN = new HashMap<>();
    private static final Map<UUID, Integer> FALLS = new HashMap<>();
    private static @Nullable ServerBossEvent bar;
    private static Script.@Nullable Runner runner;
    private static @Nullable Duel duel;
    private static long since;
    private static long saidAt;
    /** Until then he leaves you alone: he was thrown off, or you only just got up. */
    private static long quietUntil;
    private static long shovedAt;
    private static int shoves;
    private static int steveSwing;
    private static float heardAt = 1f;

    static {
        ServerLivingEntityEvents.ALLOW_DEATH.register(LastFight::allowDeath);
        // While you're on the ground nobody kicks you, and before and after the fight nothing hurts you at all.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer p) || !down(p)
                && (!Finale.spared(p) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)));
    }

    /** Only so the listener above is there from the start. */
    public static void init() {}

    public static boolean active() {
        return stage != Stage.NONE;
    }

    public static boolean found(Piece piece) {
        return FOUND.contains(piece) || stage == Stage.POWER || stage == Stage.DUEL;
    }

    /** How often Steve threw him off somebody. */
    public static int shoves() {
        return shoves;
    }

    /** He still has his commands, and he's after you with all of them. */
    public static boolean commanding() {
        return stage == Stage.REMEMBER;
    }

    public static String status() {
        return "fight " + stage + ", pieces " + FOUND + " " + PROGRESS + (duel == null ? "" : ", he is " + duel.doing() + " at " + Math.round(duel.left() * 100) + "%")
                + ", falls " + FALLS.values();
    }

    public static void reset() {
        stage = Stage.NONE;
        PROGRESS.clear();
        FOUND.clear();
        DOWN.clear();
        FALLS.clear();
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        runner = null;
        duel = null;
        since = 0;
        saidAt = 0;
        quietUntil = 0;
        shovedAt = 0;
        shoves = 0;
        heardAt = 1f;
        heardShield = 0;
        want = null;
    }

    static void begin(MinecraftServer server, List<ServerPlayer> inside, long now) {
        reset();
        stage = Stage.REMEMBER;
        since = now;
        runner = new Script.Runner(Script.FIGHT_BEGINS, now);
        bar = new ServerBossEvent(UUID.randomUUID(), Component.literal("What Steve remembers"), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_6);
        bar.setProgress(0f);
        for (ServerPlayer p : inside) {
            bar.addPlayer(p);
            Fx.title(p, Component.literal("THE LAST FIGHT").withStyle(ChatFormatting.WHITE),
                    Component.literal("Get to the four lights").withStyle(ChatFormatting.GRAY), 10, 90, 20);
            Fx.shake(p, 30);
        }
        StoryLog.beat(server, null, "last_fight");
        LeftBehind.LOGGER.info("The last fight: he has his commands, Steve is remembering ({} player(s))", inside.size());
    }

    /** Every tick while it lasts. Returns true once he's beaten and everything about it has been said. */
    static boolean tick(MinecraftServer server, ServerLevel dream, @Nullable Herobrine him, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now,
                        Script.Cast cast) {
        if (bar != null) for (ServerPlayer p : inside) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
        getUp(dream, steve, inside);
        boolean said = runner == null || runner.tick(now, cast);
        if (said) runner = null;
        switch (stage) {
            case REMEMBER -> remember(server, dream, him, steve, inside, now, cast);
            case POWER -> {
                if (steve != null && now % 4 == 0) {
                    dream.sendParticles(ParticleTypes.ENCHANT, steve.getX(), steve.getY() + 2.2, steve.getZ(), 6, 0.6, 0.4, 0.6, 0.4);
                }
            }
            case DUEL -> fight(dream, him, steve, inside, now, cast);
            case BEATEN -> {
                if (steve != null) steve.backUp();
                return said;
            }
            default -> { }
        }
        return false;
    }

    // ---- he has his commands -------------------------------------------------------------------------------

    private static void remember(MinecraftServer server, ServerLevel dream, @Nullable Herobrine him, @Nullable OriginalSteve steve, List<ServerPlayer> inside,
                                 long now, Script.Cast cast) {
        LoreLedger ledger = LoreLedger.get(server);
        // He comes once they've stopped talking. If he loses you, he doesn't stay lost for long.
        if (him != null && now - since > 210 && now >= quietUntil && him.mode() != Herobrine.Mode.HUNT) {
            ServerPlayer p = nearest(him, inside);
            if (p != null) him.startHunt(dream, p);
        }
        if (steve != null) shove(dream, him, steve, inside, now);
        if (want != null && runner == null) {
            Script.say(want, cast);
            want = null;
        }
        for (Piece piece : Piece.values()) {
            if (FOUND.contains(piece)) continue;
            Vec3 at = piece.at();
            if (now % 5 == 0) {
                // A column of light over what's still missing, so nobody has to ask where.
                for (int i = 0; i < 6; i++) dream.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1 + i * 2.2, at.z, 1, 0.1, 0.6, 0.1, 0.0);
            }
            ServerPlayer here = null;
            for (ServerPlayer p : inside) {
                if (!down(p) && p.position().multiply(1, 0, 1).distanceTo(at.multiply(1, 0, 1)) < NEAR && Math.abs(p.getY() - at.y) < 5) here = p;
            }
            int need = ledger.saved(who(piece)) ? STAY : STAY_ALONE;
            int have = PROGRESS.getOrDefault(piece, 0);
            if (here != null) {
                PROGRESS.put(piece, ++have);
                if (now % 3 == 0) dream.sendParticles(ParticleTypes.ENCHANT, at.x, at.y + 1.5, at.z, 5, 0.5, 0.5, 0.5, 0.5);
                if (have % 20 == 1) Fx.soundTo(here, at, ModSounds.CROSSING_HUM, SoundSource.AMBIENT, 0.6f, 0.8f + have / (float) need * 0.6f);
                if (have >= need) found(piece, dream, him, inside, now);
            } else if (have > 0 && now % 3 == 0) {
                PROGRESS.put(piece, have - 1);
            }
        }
        if (bar != null) {
            float part = 0;
            for (Piece piece : Piece.values()) {
                int need = ledger.saved(who(piece)) ? STAY : STAY_ALONE;
                part += FOUND.contains(piece) ? 1f : Math.min(1f, PROGRESS.getOrDefault(piece, 0) / (float) need);
            }
            bar.setProgress(Math.min(1f, part / Piece.values().length));
        }
        if (FOUND.size() == Piece.values().length && runner == null) {
            stage = Stage.POWER;
            since = now;
            runner = new Script.Runner(Script.POWER, now);
            for (ServerPlayer p : inside) {
                Dread.stop(p);
                Fx.stopSound(p, ModSounds.CHASE);
                Fx.dread(p, 0f);
            }
            StoryLog.beat(server, null, "deop");
            LeftBehind.LOGGER.info("The last fight: Steve remembers");
        }
    }

    private static Witnesses.Who who(Piece piece) {
        return switch (piece) {
            case ROSES -> Witnesses.Who.RANA;
            case HOUSE -> Witnesses.Who.CARTOGRAPHER;
            case TREE -> Witnesses.Who.BEAST_BOY;
            case BRIDGE -> Witnesses.Who.BLACK_STEVE;
        };
    }

    /**
     * He said he'd keep him looking at him, and he does: when Herobrine has nearly got somebody, Steve throws him off them.
     * The more he remembers, the sooner he can do it again.
     */
    private static void shove(ServerLevel dream, @Nullable Herobrine him, OriginalSteve steve, List<ServerPlayer> inside, long now) {
        if (him == null || him.mode() != Herobrine.Mode.HUNT) {
            if (now % 20 == 0 && steve.getNavigation().isDone() && !inside.isEmpty() && steve.distanceTo(inside.getFirst()) > 7) steve.getNavigation().moveTo(inside.getFirst(), 1.1);
            return;
        }
        ServerPlayer near = nearest(him, inside);
        if (near == null) return;
        steve.getLookControl().setLookAt(him, 30f, 30f);
        if (now % 10 == 0 && steve.distanceTo(near) > 4) steve.getNavigation().moveTo(near, 1.2);
        if (him.staring() || him.distanceTo(near) > 4.5 || steve.distanceTo(him) > 20 || now - shovedAt < 20L * (20 - 4 * FOUND.size())) return;
        shovedAt = now;
        shoves++;
        steve.swingForAttack(InteractionHand.MAIN_HAND);
        Vec3 from = steve.getEyePosition();
        Vec3 to = him.position().add(0, 1.2, 0);
        for (int i = 1; i <= 16; i++) {
            Vec3 at = from.lerp(to, i / 16.0);
            dream.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.02);
        }
        him.thrown(him.position().subtract(near.position()).multiply(1, 0, 1).normalize());
        Fx.sound(steve, ModSounds.CROSSING_HUM, SoundSource.NEUTRAL, 1.2f, 1.7f);
        if (want == null) want = Script.STEVE_SHOVES.get(dream.getRandom().nextInt(Script.STEVE_SHOVES.size()));
        LeftBehind.LOGGER.info("The last fight: Steve throws him off {}", near.getName().getString());
    }

    private static void found(Piece piece, ServerLevel dream, @Nullable Herobrine him, List<ServerPlayer> inside, long now) {
        FOUND.add(piece);
        // What was his goes back to Steve, and for a moment there's less of him to go after you.
        quietUntil = now + 20 * 3;
        if (him != null && him.mode() == Herobrine.Mode.HUNT) him.vanish(dream, false);
        Vec3 at = piece.at();
        dream.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 60, 0.3, 0.8, 0.3, 0.2);
        for (ServerPlayer p : inside) {
            Dread.stop(p);
            Fx.stopSound(p, ModSounds.CHASE);
            Fx.dread(p, 0f);
        }
        List<Script.Line> lines = new ArrayList<>(List.of(piece.word));
        if (FOUND.size() < 4) lines.add(FOUND.size() == 1 ? Script.GOT_ONE : FOUND.size() == 2 ? Script.GOT_TWO : Script.GOT_THREE);
        runner = new Script.Runner(lines, now);
        for (ServerPlayer p : inside) {
            Fx.title(p, Component.empty(), Component.literal(piece.title + "  " + FOUND.size() + " of 4").withStyle(ChatFormatting.AQUA), 5, 40, 15);
            Score.play(p, Score.NEXT);
        }
        LeftBehind.LOGGER.info("The last fight: {} ({} of 4)", piece, FOUND.size());
    }

    // ---- Steve writes one thing ----------------------------------------------------------------------------

    /** The cues in the lines of the fight. True if it was one of them. */
    static boolean cue(MinecraftServer server, String what, @Nullable Herobrine him, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        switch (what) {
            case "fight" -> { }
            case "deop" -> {
                // He writes it the way the other one does: letter by letter, in the air, where everybody can read it.
                if (steve != null && !inside.isEmpty()) {
                    steve.getNavigation().stop();
                    if (him != null) steve.lookAt(EntityAnchorArgument.Anchor.EYES, him.getEyePosition());
                    steve.swingForAttack(InteractionHand.MAIN_HAND);
                    Dread.command(inside.getFirst(), steve, Command.DEOP, now, 0f, 0f, how -> deop(him, steve, inside));
                } else {
                    deop(him, steve, inside);
                }
            }
            case "arm" -> arm(inside);
            case "duel" -> startDuel(him, inside, now);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** It runs. What he took is gone, and it breaks in his hand. */
    private static void deop(@Nullable Herobrine him, @Nullable OriginalSteve steve, List<ServerPlayer> inside) {
        for (ServerPlayer p : inside) {
            // The way the game itself would say it.
            p.sendSystemMessage(Component.literal("[Steve: Made Herobrine no longer a server operator]").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            if (!Dread.hasClient(p)) Fx.title(p, Component.literal("/deop Herobrine").withStyle(ChatFormatting.WHITE), Component.empty(), 5, 50, 20);
            Fx.shake(p, 60);
        }
        if (steve != null && steve.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.END_ROD, steve.getX(), steve.getY() + 1.2, steve.getZ(), 80, 0.4, 0.8, 0.4, 0.25);
            Fx.sound(steve, ModSounds.CROSSING_HUM, SoundSource.AMBIENT, 2f, 1.6f);
        }
        if (him != null && !him.gone()) {
            him.setForm(Form.MORTAL);
            Dread.shatter(him);
        }
    }

    /** He can still write a few things himself: whoever came with empty hands doesn't have to fight him with them. */
    private static void arm(List<ServerPlayer> inside) {
        boolean gave = false;
        for (ServerPlayer p : inside) {
            boolean sword = false;
            boolean shield = false;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                sword |= s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES) || s.is(Items.TRIDENT) || s.is(Items.MACE);
                shield |= s.is(Items.SHIELD);
            }
            if (!sword) give(p, new ItemStack(Items.DIAMOND_SWORD));
            if (!shield) give(p, new ItemStack(Items.SHIELD));
            gave |= !sword;
            if (p.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 60 * 10, 0, true, false, true));
        }
        if (gave) want = Script.TAKE_THESE;
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        p.sendSystemMessage(Component.literal("[Steve: Gave 1 ").append(stack.getDisplayName()).append(" to ").append(p.getDisplayName()).append("]")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        if (stack.is(Items.SHIELD) && p.getOffhandItem().isEmpty()) p.setItemSlot(EquipmentSlot.OFFHAND, stack);
        else if (!p.getInventory().add(stack)) p.spawnAtLocation(p.level(), stack);
    }

    private static void startDuel(@Nullable Herobrine him, List<ServerPlayer> inside, long now) {
        if (him == null) return;
        stage = Stage.DUEL;
        since = now;
        saidAt = now;
        heardAt = 1f;
        float health = 180f + 70f * Math.max(0, inside.size() - 1);
        duel = him.startDuel(health, new Duel.Watcher() {
            @Override
            public void hit(LivingEntity target) {
                say(Script.HIM_HITS, 0.25f);
            }

            @Override
            public void hurt(float left) {
                // At three quarters, half and a quarter he says so himself.
                for (float mark : new float[]{0.75f, 0.5f, 0.25f}) {
                    if (left <= mark && heardAt > mark) {
                        heardAt = mark;
                        want = Script.HIM_HURT.get(Math.min(Script.HIM_HURT.size() - 1, mark > 0.6f ? 0 : mark > 0.3f ? 1 : 2));
                        return;
                    }
                }
            }

            @Override
            public void eats() {
                want = Script.HE_EATS;
            }

            @Override
            public void blocks() {
                if (heardShield++ == 2) want = Script.HE_BLOCKS;
            }

            @Override
            public void beaten() {
                stage = Stage.BEATEN;
                runner = new Script.Runner(Script.BEATEN, him.level().getServer().overworld().getGameTime() + 20);
                if (bar != null) bar.removeAllPlayers();
                StoryLog.beat(him.level().getServer(), null, "beaten");
                Journal.unlock(him.level().getServer(), "note_last_fight");
                LeftBehind.LOGGER.info("The last fight: he's beaten, after {} s and {} fall(s)", (him.level().getServer().overworld().getGameTime() - since) / 20,
                        FALLS.values().stream().mapToInt(i -> i).sum());
            }
        });
        if (bar != null) {
            bar.setName(Component.literal("Herobrine"));
            bar.setColor(BossEvent.BossBarColor.WHITE);
            bar.setOverlay(BossEvent.BossBarOverlay.PROGRESS);
            bar.setProgress(1f);
        }
        for (ServerPlayer p : inside) Fx.title(p, Component.empty(), Component.literal("He can be hurt now.").withStyle(ChatFormatting.WHITE), 5, 50, 20);
        LeftBehind.LOGGER.info("The last fight: he has no commands left, {} health", health);
    }

    private static int heardShield;
    /** Something somebody wants to say as soon as nobody else is talking. */
    private static Script.@Nullable Line want;

    private static void say(List<Script.Line> pool, float chance) {
        if (want == null && Math.random() < chance) want = pool.get((int) (Math.random() * pool.size()));
    }

    // ---- he's a player now ---------------------------------------------------------------------------------

    private static void fight(ServerLevel dream, @Nullable Herobrine him, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now, Script.Cast cast) {
        if (duel == null || him == null) return;
        if (bar != null) bar.setProgress(Math.clamp(duel.left(), 0f, 1f));
        if (want != null && runner == null && now - saidAt > 80) {
            Script.say(want, cast);
            want = null;
            saidAt = now;
        } else if (now - saidAt > 20 * 14) {
            say(Script.STEVE_CALLS, 1f);
        }
        // He doesn't get to run from the middle, and neither do you.
        if (him.position().distanceTo(Vec3.atCenterOf(Finale.MIDDLE)) > 48) him.getNavigation().moveTo(Finale.MIDDLE.getX(), Finale.MIDDLE.getY(), Finale.MIDDLE.getZ(), 1.2);
        // Steve is in this too. He isn't as good at it as either of you, but he doesn't stop.
        if (steve == null || steve.down()) return;
        steve.getLookControl().setLookAt(him, 30f, 30f);
        double d = steve.distanceTo(him);
        if (d > 2.6) {
            if (now % 10 == 0) steve.getNavigation().moveTo(him, 1.1);
        } else {
            steve.getNavigation().stop();
            if (--steveSwing <= 0 && steve.hasLineOfSight(him)) {
                steveSwing = 24 + dream.getRandom().nextInt(16);
                steve.swingForAttack(InteractionHand.MAIN_HAND);
                him.hurtServer(dream, dream.damageSources().mobAttack(steve), 4f);
            }
        }
    }

    // ---- going down ----------------------------------------------------------------------------------------

    public static boolean down(ServerPlayer p) {
        return DOWN.containsKey(p.getUUID());
    }

    /** Nobody dies in the last fight. You go down, and Steve gets you up. */
    private static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (!active()) return true;
        if (entity instanceof Herobrine him && him.duel() != null && him.duel() == duel) {
            him.duel().fall();
            return false;
        }
        if (!(entity instanceof ServerPlayer p) || !DreamWorld.is(p.level()) || !Expedition.get(p.level().getServer()).isIn(p.getUUID())) return true;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !(source.getEntity() instanceof Herobrine)) return true; // the void, /kill
        p.setHealth(1f);
        if (down(p)) return false;
        DOWN.put(p.getUUID(), 70);
        FALLS.merge(p.getUUID(), 1, Integer::sum);
        p.removeAllEffects();
        p.clearFire();
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 9, true, false, false));
        Fx.blackout(p, 60);
        want = Script.YOU_FELL;
        quietUntil = Math.max(quietUntil, dreamTime(p) + 20 * 9);
        // It costs something.
        if (stage == Stage.REMEMBER && !FOUND.isEmpty() && FOUND.size() < 4) {
            Piece lost = FOUND.removeLast();
            PROGRESS.put(lost, 0);
            Fx.title(p, Component.empty(), Component.literal(lost.title + " slipped away from him again").withStyle(ChatFormatting.GRAY), 10, 60, 20);
        } else if (stage == Stage.DUEL && duel != null) {
            duel.wonRound(15f, heardAt);
        }
        return false;
    }

    private static long dreamTime(ServerPlayer p) {
        return p.level().getServer().overworld().getGameTime();
    }

    private static void getUp(ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside) {
        for (ServerPlayer p : inside) {
            Integer left = DOWN.get(p.getUUID());
            if (left == null) continue;
            if (left > 0) {
                DOWN.put(p.getUUID(), left - 1);
                if (left == 40) {
                    // On your feet next to Steve, not next to him.
                    Vec3 to = steve != null ? steve.position() : Vec3.atBottomCenterOf(Finale.MIDDLE);
                    // (A step to the side, so the first thing you see isn't the inside of his nose.)
                    for (int side = 0; side < 8; side++) {
                        Vec3 at = to.add(Math.cos(side * Math.PI / 4) * 1.8, 0, Math.sin(side * Math.PI / 4) * 1.8);
                        if (!dream.noCollision(p, p.getType().getDimensions().makeBoundingBox(at))) continue;
                        to = at;
                        break;
                    }
                    p.teleportTo(to.x, to.y, to.z);
                }
                continue;
            }
            DOWN.remove(p.getUUID());
            p.setHealth(Math.max(p.getHealth(), p.getMaxHealth() * 0.7f));
            p.getFoodData().eat(8, 0.6f);
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 3, true, false, false));
        }
    }

    private static @Nullable ServerPlayer nearest(Herobrine him, List<ServerPlayer> inside) {
        ServerPlayer best = null;
        for (ServerPlayer p : inside) {
            if (!p.isAlive() || p.isSpectator() || down(p)) continue;
            if (best == null || p.distanceToSqr(him) < best.distanceToSqr(him)) best = p;
        }
        return best;
    }

    /** For the test command. */
    public static boolean skipTo(MinecraftServer server, String what, @Nullable Herobrine him, List<ServerPlayer> inside, long now) {
        switch (what) {
            case "pieces" -> {
                for (Piece p : Piece.values()) if (!FOUND.contains(p)) FOUND.add(p);
                runner = null;
            }
            case "duel" -> {
                runner = null;
                startDuel(him, inside, now);
            }
            case "win" -> {
                if (duel != null) duel.fall();
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
