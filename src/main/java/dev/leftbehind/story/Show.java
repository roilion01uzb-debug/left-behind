package dev.leftbehind.story;

import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.dream.Crossing;
import dev.leftbehind.dream.LastFight;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * {@code /leftbehind show}: everything he can do, one thing after another, with its name at the top of the screen, for
 * somebody who doesn't want to wait for the story to get there. He is only acting: nothing here hurts, nothing in the
 * world or in the story changes, and whatever it did to you is undone when it ends.
 */
public final class Show {
    /** What happens in one part, called every tick from 0. */
    private interface Play {
        void at(Show show, int t);
    }

    /**
     * @param name     what to type after {@code /leftbehind show}
     * @param title    at the top of the screen
     * @param hint     above the hotbar for the first seconds
     * @param form     what he is in it
     * @param distance how far from you he stands
     * @param length   in ticks; a command adds the time he needs to write it
     */
    private record Part(String name, String title, String hint, Form form, double distance, int length, Play play) {}

    private static final List<Part> PARTS = List.of(
            new Part("ghost", "The ghost", "All there is of him until he gets out: half as strong, and cold", Form.GHOST, 4.5, 150, Show::ghost),
            new Part("leave", "The ghost leaves", "He comes apart from the feet up", Form.GHOST, 4.5, 60, (s, t) -> {
                if (t == 14 && s.him != null) s.him.vanish(s.level, false);
            }),
            new Part("through", "Straight through you", "He draws back, and then he comes. Stand still to feel it", Form.GHOST, 9, 150, (s, t) -> {
                if (t == 25) Dread.through(s.him(), s.player, null);
            }),
            new Part("eyes", "You are being watched", "Look round. They shut when you look at them", null, 0, 330, (s, t) -> {
                if (t == 5) Dread.watched(s.player, 215, 16);
            }),
            new Part("back", "He's behind you, isn't he?", "Stand still, then turn round. Then turn round again", Form.GHOST, 7, 300, (s, t) -> {
                if (t == 20) Dread.behindYou(s.player, s.him(), seen -> {
                    if (s.him != null) s.him.vanish(s.level, false);
                });
            }),
            new Part("real", "All of him", "Out of his prison, with the command block at his hand", Form.REAL, 4.5, 190, Show::real),
            new Part("shadow", "His shadow", "What the lightning leaves of him", Form.REAL, 5, 110, (s, t) -> {
                if (t == 10) Dread.shadow(s.him(), 80);
            }),
            new Part("rift", "He steps through", "Out of one hole, into another", Form.REAL, 7, 130, (s, t) -> {
                if (t == 10 || t == 50 || t == 90) s.stepTo(t == 50 ? 4.5 : 7, t == 10 ? 30 : t == 50 ? -30 : 0);
            }),
            new Part("walk", "He comes for you", "Unhurried, until he's close", Form.REAL, 10, 190, Show::walk),
            command("strike", "Lightning strike", "It hits the glowing ground, not you: step off it", Command.STRIKE, 9, 75),
            command("crack", "The ground splits", "It runs from him to you: step aside", Command.CRACK, 9, 90),
            command("storm", "The storm", "Look up", Command.STORM, 9, 150),
            command("giant", "The giant", "The ground rolls away from his foot: jump over it", Command.GIANT, 15, 225),
            command("freeze", "Time stands still", "For everybody but you and him. Walk, or he reaches you", Command.FREEZE, 11, 215),
            command("lights", "The lights go out", "Watch the torches", Command.LIGHTS, 9, 110),
            command("dark", "Blind", "He takes your eyes for a moment", Command.DARK, 7, 110),
            command("lift", "Lifted", "He picks you up (not while you're flying)", Command.LIFT, 8, 100),
            command("come", "Come here", "He brings you to him", Command.COME, 10, 60),
            command("behind", "Behind you", "Turn round", Command.BEHIND, 8, 90),
            command("turn", "Look at me", "He turns your head", Command.TURN, 12, 60),
            command("copies", "More than one", "Look round. Only one of them is him", Command.COPIES, 8, 195),
            command("silence", "Silence", "Nothing makes a sound any more, not even him", Command.SILENCE, 9, 160),
            command("night", "Midnight", "He takes the day away", Command.NIGHT, 8, 150),
            new Part("glass", "Hit", "What it looks like when he hits you", Form.REAL, 7, 80, (s, t) -> {
                if (t == 15) Dread.glass(s.player, 0.7F);
            }),
            new Part("double", "Not only your eyes", "Somebody else is looking through them", Form.REAL, 7, 80, (s, t) -> {
                if (t == 15) Dread.frames(s.player, 45);
            }),
            new Part("sky", "The eyes in the sky", "Look up", Form.REAL, 12, 150, (s, t) -> {
                if (t == 10) Dread.sky(s.player, 120, s.him().position());
            }),
            new Part("presence", "Something is near", "You can't see it. In a dark tunnel it has eyes", null, 0, 170, (s, t) -> {
                if (t % 20 == 0 && t < 120) Dread.presence(s.player, 0.9F, s.player.position().subtract(s.player.getViewVector(1F).multiply(1, 0, 1).normalize().scale(8)).add(0, 1.5, 0));
            }),
            new Part("stare", "The death stare", "Look away or put a wall between you. Here he won't kill you", Form.REAL, 11, 200, Show::stare),
            new Part("shatter", "His command block breaks", "The last fight: from here on he's only a very good player", Form.REAL, 5, 150, (s, t) -> {
                if (t == 25) Dread.shatter(s.him());
                if (t == 34) s.him().setForm(Form.MORTAL);
            }));

    /** How long you still can't be hurt after it has ended: a bolt may be on its way, or you're in the air. */
    private static final int SAFE_AFTER = 100;

    private static @Nullable Show now;
    private static @Nullable UUID safe;
    private static int safeFor;

    private final ServerPlayer player;
    private final ServerLevel level;
    private final List<Part> parts;
    private final ServerBossEvent bar;
    private final boolean levitating, blind;
    private int at = -1;
    /** Before the part begins: he has just been put there, and your game has to hear of him first. */
    private int wait;
    private int t;
    private int length;
    /** The tick his command runs in, or -1. */
    private int runs = -1;
    private int noRoom;
    private @Nullable Herobrine him;
    private @Nullable Vec3 wasAt, broughtTo;
    /** Torches only you can see, for the lights to have something to put out. */
    private final List<BlockPos> torches = new ArrayList<>();

    private Show(ServerPlayer player, List<Part> parts) {
        this.player = player;
        this.level = player.level();
        this.parts = parts;
        this.levitating = player.hasEffect(MobEffects.LEVITATION);
        this.blind = player.hasEffect(MobEffects.BLINDNESS);
        this.bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        this.bar.addPlayer(player);
    }

    // ---- from the command -----------------------------------------------------------------------------------

    public static List<String> names() {
        return PARTS.stream().map(Part::name).toList();
    }

    /**
     * Everything, or only one part.
     *
     * @return what is in the way, or null when he is on his way out
     */
    public static @Nullable String start(ServerPlayer player, @Nullable String only) {
        List<Part> parts = only == null ? PARTS : PARTS.stream().filter(p -> p.name().equals(only.toLowerCase(Locale.ROOT))).toList();
        if (parts.isEmpty()) return "There's no \"" + only + "\". Try one of: " + String.join(", ", names());
        if (!Dread.hasClient(player)) return "Your game can't show his effects: Left Behind has to be installed on your side too.";
        if (now != null && now.player != player) return now.player.getName().getString() + " is watching it right now.";
        if (now != null) now.end();
        if (LastFight.active() || Crossing.preparing() || Crossing.dreaming(player.level())) return "Not in there. Wake up first.";
        if (StoryDirector.activeHerobrine() != null) return "He's already here, and he isn't acting. Try again when he has gone.";
        if (Scenes.busy() || Haunt.running()) return "Something is going on already. Try again in a minute.";
        if (dev.leftbehind.memory.SteveMemory.get(player.level().getServer()).mood().inEpisode()) return "Not now. Steve isn't himself.";
        Show show = new Show(player, parts);
        if (parts.getFirst().form() != null && show.room(parts.getFirst().distance(), 0) == null) {
            show.bar.removeAllPlayers();
            return "There's no room for him here. Stand somewhere more open and try again.";
        }
        now = show;
        if (only == null) {
            player.sendSystemMessage(Component.literal("Everything he can do, " + parts.size() + " parts, about five minutes. You can't get hurt.").withStyle(ChatFormatting.GRAY));
            player.sendSystemMessage(Component.literal("Next one: ").withStyle(ChatFormatting.GRAY).append(click("/leftbehind show next"))
                    .append(Component.literal("   Stop: ").withStyle(ChatFormatting.GRAY)).append(click("/leftbehind show stop")));
        }
        long hour = show.level.getOverworldClockTime() % 24000L;
        if (hour < 12500 && show.level.canSeeSky(player.blockPosition().above())) {
            // Forward, never back to a time of the first day: the story counts the days.
            player.sendSystemMessage(Component.literal("It looks best in the dark: ").withStyle(ChatFormatting.GRAY).append(click("/time add " + (13400 - hour))));
        }
        show.begin(0);
        LeftBehind.LOGGER.info("Show for {}: {}", player.getName().getString(), only == null ? "everything" : only);
        return null;
    }

    private static Component click(String command) {
        return Component.literal(command).withStyle(s -> s.withColor(ChatFormatting.WHITE).withUnderlined(true).withClickEvent(new ClickEvent.SuggestCommand(command)));
    }

    public static boolean next() {
        if (now == null) return false;
        now.advance();
        return true;
    }

    public static boolean stop() {
        if (now == null) return false;
        now.end();
        return true;
    }

    /** The name of the part that is on, or null (for the tests). */
    public static @Nullable String playing() {
        return now == null || now.at < 0 ? null : now.parts.get(now.at).name();
    }

    /** How far into the part it is, or -1 while he is still being put in his place (for the tests). */
    public static int age() {
        return now == null || now.wait > 0 ? -1 : now.t;
    }

    /** The tick of this part his command runs in, or -1 (for the tests). */
    public static int runsAt() {
        return now == null ? -1 : now.runs;
    }

    // ---- while it lasts -------------------------------------------------------------------------------------

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !entity.getUUID().equals(safe) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
    }

    public static void reset() {
        now = null;
        safe = null;
    }

    public static void tick(MinecraftServer server) {
        if (now != null) {
            if (!now.player.getUUID().equals(safe)) {
                unsafe(server);
                safe = now.player.getUUID();
                Dread.harmless(now.player, true);
            }
            safeFor = SAFE_AFTER;
            now.tick();
        } else if (safe != null && --safeFor <= 0) {
            unsafe(server);
        }
    }

    private static void unsafe(MinecraftServer server) {
        ServerPlayer was = safe == null ? null : server.getPlayerList().getPlayer(safe);
        if (was != null) Dread.harmless(was, false);
        safe = null;
    }

    private void tick() {
        if (player.isRemoved() || !player.isAlive() || player.level() != level) {
            end();
            return;
        }
        Herobrine other = StoryDirector.activeHerobrine();
        if (other != null && other != him) {
            player.sendSystemMessage(Component.literal("The show is over. This one isn't acting.").withStyle(ChatFormatting.GRAY));
            end();
            return;
        }
        Part part = parts.get(at);
        if (wait > 0) {
            // Nowhere to put him: he waits until you stand somewhere better.
            if (part.form() != null && him == null && !place(part)) {
                if (noRoom++ % 40 == 0) player.sendOverlayMessage(Component.literal("There's no room for him here. Stand somewhere more open").withStyle(ChatFormatting.GRAY));
                if (noRoom > 20 * 60) end();
                return;
            }
            if (--wait > 0) return;
        }
        if (him != null && him.gone() && !part.name().equals("leave") && !part.name().equals("back")) {
            // Something took him away in the middle of it. Again, then.
            begin(at);
            return;
        }
        if (t == 0 || t == 45 || t == runs) player.sendOverlayMessage(Component.literal(part.hint()).withStyle(ChatFormatting.GRAY));
        part.play().at(this, t);
        if (him != null && !him.gone()) face(him);
        t++;
        bar.setProgress(Math.clamp(t / (float) length, 0F, 1F));
        if (t >= length) advance();
    }

    private void advance() {
        undo();
        if (at + 1 < parts.size()) begin(at + 1);
        else end();
    }

    private void begin(int which) {
        at = which;
        Part part = parts.get(which);
        t = 0;
        runs = -1;
        noRoom = 0;
        length = part.length();
        String count = parts.size() > 1 ? "   " + (which + 1) + " / " + parts.size() : "";
        bar.setName(Component.literal(part.title()).append(Component.literal(count).withStyle(ChatFormatting.GRAY)));
        bar.setProgress(0F);
        wait = 14;
        if (part.form() == null) {
            leave();
        } else if (him == null || him.gone() || !place(part)) {
            // A new one, once there is room (see tick).
            if (him != null && !him.gone()) him.discard();
            StoryDirector.giveBack(him);
            him = null;
        }
    }

    /** What the part did to you, undone. */
    private void undo() {
        if (him != null) Dread.interrupt(him);
        Dread.stop(player);
        for (BlockPos pos : torches) player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
        torches.clear();
        if (!levitating) player.removeEffect(MobEffects.LEVITATION);
        if (!blind) player.removeEffect(MobEffects.BLINDNESS);
        // Brought to him, and still there: back to where you were.
        if (wasAt != null && broughtTo != null && player.position().distanceToSqr(broughtTo) < 3 * 3) {
            player.teleportTo(level, wasAt.x, wasAt.y, wasAt.z, java.util.Set.of(), player.getYRot(), player.getXRot(), false);
        }
        wasAt = null;
        broughtTo = null;
        player.resetFallDistance();
    }

    private void end() {
        if (now == this) now = null;
        if (!player.isRemoved()) undo();
        leave();
        bar.removeAllPlayers();
    }

    private void leave() {
        if (him != null && !him.gone()) him.vanish(level, false);
        StoryDirector.giveBack(him);
        him = null;
    }

    private Herobrine him() {
        return java.util.Objects.requireNonNull(him);
    }

    // ---- where he stands ------------------------------------------------------------------------------------

    /** In front of you, as what he is in this part. False if there's no room for him anywhere near. */
    private boolean place(Part part) {
        Vec3 spot = room(part.distance(), 0);
        if (spot == null) return false;
        if (him == null || him.gone()) {
            Herobrine h = ModEntities.HEROBRINE.create(level, EntitySpawnReason.COMMAND);
            if (h == null) return false;
            h.perform();
            h.setForm(part.form());
            h.snapTo(spot.x, spot.y, spot.z, 0F, 0F);
            face(h);
            level.addFreshEntity(h);
            him = h;
            StoryDirector.lend(h);
            return true;
        }
        him.setForm(part.form());
        Dread.animate(him, "auto");
        move(him, spot);
        return true;
    }

    private void stepTo(double distance, double turned) {
        Vec3 spot = room(distance, turned);
        if (spot != null && him != null) move(him, spot);
    }

    private void move(Herobrine h, Vec3 spot) {
        if (h.position().distanceToSqr(spot) < 1.2 * 1.2) return;
        Dread.stepOut(h);
        h.setDeltaMovement(Vec3.ZERO);
        h.snapTo(spot.x, spot.y, spot.z, h.getYRot(), 0F);
        face(h);
    }

    private void face(Herobrine h) {
        h.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        h.setYHeadRot(h.getYRot());
        h.setYBodyRot(h.getYRot());
    }

    /** Somewhere he can stand and you can see him: where you're looking if there's room, otherwise as near to that as it gets. */
    private @Nullable Vec3 room(double distance, double turned) {
        double yaw = player.getYRot() + turned;
        for (double shorter : new double[] {1.0, 0.8, 0.6}) {
            double d = Math.max(2.5, distance * shorter);
            for (int off : new int[] {0, 12, -12, 25, -25, 45, -45, 70, -70, 100, -100, 140, -140, 180}) {
                double a = Math.toRadians(yaw + off);
                double x = player.getX() - Math.sin(a) * d, z = player.getZ() + Math.cos(a) * d;
                for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3, -4, -5, -6, -8, -10}) {
                    BlockPos feet = BlockPos.containing(x, player.getY() + 0.1 + dy, z);
                    if (!standable(feet)) continue;
                    Vec3 spot = new Vec3(x, feet.getY(), z);
                    if (seen(spot)) return spot;
                }
            }
        }
        return null;
    }

    private boolean standable(BlockPos feet) {
        BlockPos below = feet.below();
        return level.isLoaded(feet) && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) && open(feet) && open(feet.above());
    }

    private boolean open(BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
    }

    private boolean seen(Vec3 spot) {
        return level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), spot.add(0, 1.62, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    // ---- the parts ------------------------------------------------------------------------------------------

    /** He writes it plainly (no change of mind, no mercy) and it happens. {@code after} is how long there is to see. */
    private static Part command(String name, String title, String hint, Command command, double distance, int after) {
        return new Part(name, title, hint, Form.REAL, distance, after + 80, (s, t) -> s.write(command, t, after));
    }

    private void write(Command command, int t, int after) {
        if (t == 0) {
            if (command == Command.LIGHTS) torches();
            runs = Dread.command(player, him(), command, level.getRandom().nextLong(), 0F, 0F, null);
            length = runs + after;
        }
        // One tick before it runs: nothing may have moved you in the meantime.
        if (command == Command.COME && t == runs - 2) wasAt = player.position();
        if (command == Command.COME && t == runs + 2) broughtTo = player.position();
        if (command == Command.LIGHTS && t == runs) for (BlockPos pos : torches) player.connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()));
        // You don't hear him come nearer.
        if (command == Command.SILENCE && t == runs + 60) stepTo(5, 25);
        if (command == Command.SILENCE && t == runs + 105) stepTo(3, 0);
    }

    /** A few torches round you, if there are none: only you see them, and they were never there. */
    private void torches() {
        int real = 0;
        for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-10, -4, -10), player.blockPosition().offset(10, 6, 10))) {
            BlockState s = level.getBlockState(pos);
            if (s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_TORCH) || s.is(Blocks.SOUL_WALL_TORCH) || s.is(Blocks.SOUL_LANTERN)) real++;
        }
        if (real >= 3) return;
        for (int i = 0; i < 9; i++) {
            double a = Math.toRadians(player.getYRot() + (i - 4) * 28 + 14), d = 4 + (i * 7 % 4);
            for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
                BlockPos pos = BlockPos.containing(player.getX() - Math.sin(a) * d, player.getY() + 0.1 + dy, player.getZ() + Math.cos(a) * d);
                if (!standable(pos) || !level.getBlockState(pos).isAir()) continue;
                torches.add(pos.immutable());
                player.connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.TORCH.defaultBlockState()));
                break;
            }
        }
    }

    private static void ghost(Show s, int t) {
        // To the side and back, so what he leaves behind him in the air can be seen.
        if (t < 45 || t >= 130) return;
        Herobrine h = s.him();
        Vec3 to = s.player.position().subtract(h.position()).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-to.z, 0, to.x).scale(0.1 * Math.sin((t - 45) / 85.0 * Math.PI * 2));
        h.move(MoverType.SELF, side);
    }

    private static void real(Show s, int t) {
        switch (t) {
            case 30 -> Dread.animate(s.him(), Dread.TILT);
            case 75 -> Dread.animate(s.him(), Dread.POINT);
            case 125 -> Dread.animate(s.him(), Dread.REACH);
            default -> { }
        }
    }

    private static void walk(Show s, int t) {
        Herobrine h = s.him();
        Vec3 to = s.player.position().subtract(h.position()).multiply(1, 0, 1);
        if (t == 5) Dread.animate(h, Dread.NOTICE);
        if (t == 30) Dread.animate(h, Dread.STALK);
        if (t > 30 && t < 140 && to.length() > 2.8) h.move(MoverType.SELF, to.normalize().scale(0.085).add(0, -0.25, 0));
        if (t == 140) Dread.animate(h, Dread.LUNGE);
        if (t == 158) {
            Dread.animate(h, "auto");
            s.stepTo(8, 0);
        }
    }

    private static void stare(Show s, int t) {
        if (t != 15) return;
        int ticks = Dread.stare(s.player, s.him(), Form.REAL, 0, caught -> {
            if (now != s) return;
            s.player.sendOverlayMessage(Component.literal(caught ? "You were still looking. In the story you'd be dead" : "You looked away in time").withStyle(ChatFormatting.GRAY));
        });
        s.length = 15 + ticks + 50;
    }
}
