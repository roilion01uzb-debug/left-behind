package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.LampHouse;
import dev.leftbehind.story.Puzzles;
import dev.leftbehind.story.Relics;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.Structures;
import dev.leftbehind.talk.SpeechPayload;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A short film of 1.3 (LB_QUICK=order LB_ORDER=film): one picture per tick to FILM_DIR, and heard.txt with every sound. */
final class OrderFilm {
    private static final List<String> HEARD = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean rolling;
    private static volatile Vec3 ear = Vec3.ZERO;
    private static volatile float turned;

    private OrderFilm() {}

    static void run(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("gamerule advance_time false");
        server.runCommand("gamerule advance_weather false");
        server.runCommand("weather clear");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        FaceScenes.set(context, server);
        listen(context);
        context.runOnClient(m -> {
            m.options.fov().set(70);
            m.options.gamma().set(0.7);
        });
        // Open country.
        BlockPos plain = get(server, s -> s.overworld().findClosestBiome3d(h -> h.is(Biomes.PLAINS), me(s).blockPosition(), 6400, 32, 64).getFirst());
        server.runCommand("execute in overworld positioned " + plain.getX() + " 0 " + plain.getZ() + " run spreadplayers ~ ~ 0 8 false @p");
        context.waitTicks(200);
        fly(server);
        String only = System.getenv().getOrDefault("LB_SCENES", "sphlb");
        if (only.contains("s")) signs(context, server);
        if (only.contains("p")) pillars(context, server);
        if (only.contains("h")) hallway(context, server);
        if (only.contains("l")) lamps(context, server);
        if (only.contains("b")) box(context, server);
        FaceScenes.note("heard.txt", List.copyOf(HEARD));
        // The last pictures are only handed over once the game has drawn a few more.
        context.waitTicks(40);
        FaceScenes.save();
    }

    // ---- the scenes ----------------------------------------------------------------------------------

    private static void signs(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("time set 35200");
        BlockPos at = spot(context, server, 3);
        server.runOnServer(s -> {
            int[][] ring = {{2, 0}, {1, 1}, {0, 2}, {-1, 1}, {-2, 0}, {-1, -1}, {1, -1}};
            for (int[] r : ring) {
                BlockPos p = at.offset(r[0], 0, r[1]);
                p = new BlockPos(p.getX(), s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()), p.getZ());
                s.overworld().setBlock(p, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR), 3);
            }
        });
        Vec3 stones = Vec3.atBottomCenterOf(at);
        Vec3 from = stones.add(-0.6, 1.7, -4.2);
        cam(server, from, stones);
        context.waitTicks(80);
        server.runCommand("leftbehind summon");
        context.waitTicks(10);
        int ground = get(server, s -> s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ() + 3));
        server.runOnServer(s -> {
            steve(s).teleportTo(at.getX() + 0.5, ground, at.getZ() + 3.6);
            steve(s).orderStay();
        });
        context.waitTicks(40);
        server.runOnServer(s -> steve(s).startTalking(me(s)));
        LeftBehind.LOGGER.info("[film] stones at {}, Steve at {}", at, get(server, s -> steve(s).position()));
        glide(context, server, 40, from, stones, from, stones.add(0, 0.4, 0.8));
        say(server, "Do you ever count things without meaning to? I've been doing it all day. Seven. It's always seven.");
        glide(context, server, 50, from, stones.add(0, 0.4, 0.8), from.add(0.3, 0, 0.5), stones.add(0, 1.6, 3.6));
        glide(context, server, 85, from.add(0.3, 0, 0.5), stones.add(0, 1.6, 3.6), from.add(0.5, 0, 0.8), stones.add(0, 1.6, 3.6));
        server.runOnServer(s -> steve(s).stopTalking());
    }

    private static void pillars(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("time set 36900");
        BlockPos at = spot(context, server, 5);
        server.runOnServer(s -> Structures.build(s.overworld(), memory(s), Structures.Kind.PILLARS, at, Direction.NORTH));
        Direction out = get(server, s -> s.overworld().getBlockState(at).getValue(LecternBlock.FACING));
        Vec3 book = Vec3.atCenterOf(at);
        Vec3 away = Vec3.atLowerCornerOf(out.getUnitVec3i());
        Vec3 far = book.add(away.scale(15)).add(0, 2.4, 0);
        cam(server, far, book.add(0, 2, 0));
        context.waitTicks(100);
        glide(context, server, 70, far, book.add(0, 2, 0), book.add(away.scale(6)).add(0, 1.4, 0), book.add(0, 1, 0));
        // The book says seven.
        Vec3 reader = book.add(away.scale(1.6)).add(0, 1.1, 0);
        cam(server, reader, book.add(0, 0.4, 0));
        roll(context, server, 14);
        use(server, at, Direction.UP, ItemStack.EMPTY);
        roll(context, server, 8);
        for (int page = 1; page <= 6; page++) {
            int to = page;
            server.runOnServer(s -> me(s).containerMenu.clickMenuButton(me(s), 100 + to));
            sound(server, "minecraft:item.book.page_turn", 0.7, 1);
            roll(context, server, page == 6 ? 34 : 7);
        }
        server.runOnServer(s -> me(s).closeContainer());
        context.runOnClient(m -> m.setScreenAndShow(null));
        for (int t = 0; t < 40 && !get(server, s -> memory(s).flag("st_pillars_done")); t++) roll(context, server, 1);
        // Turn round.
        Vec3 behind = reader.add(away.scale(4)).add(0, 2.4, 0);
        for (int t = 0; t <= 24; t++) {
            double a = Math.PI * t / 24;
            Vec3 side = Vec3.atLowerCornerOf(out.getClockWise().getUnitVec3i());
            Vec3 look = reader.add(away.scale(-Math.cos(a) * 4)).add(side.scale(Math.sin(a) * 4)).add(0, t / 24.0 * 1.6, 0);
            cam(server, reader, look);
            roll(context, server, 1);
        }
        glide(context, server, 60, reader, behind, reader, behind.add(0, 0.8, 0));
    }

    private static void hallway(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("time set 36950");
        BlockPos at = spot(context, server, 3);
        Direction dir = Direction.EAST;
        server.runOnServer(s -> Structures.build(s.overworld(), memory(s), Structures.Kind.HALLWAY, at, dir));
        BlockPos start = at.relative(dir, 9).below(9);
        Vec3 along = Vec3.atLowerCornerOf(dir.getUnitVec3i());
        Vec3 top = Vec3.atBottomCenterOf(at).add(-5, 2.4, 0);
        cam(server, top, Vec3.atBottomCenterOf(at).add(3, -1.5, 0));
        context.waitTicks(100);
        roll(context, server, 34);
        Vec3 eye = Vec3.atBottomCenterOf(start).add(0, 1.62, 0);
        glide(context, server, 90, eye.add(along.scale(9)), eye.add(along.scale(12)).add(0, -0.1, -0.5), eye.add(along.scale(27)), eye.add(along.scale(31)).add(0, 0, 0.4));
        List<BlockPos> right = get(server, s -> Puzzles.rightButtons(memory(s)));
        Vec3 stand = eye.add(along.scale(28.2)).add(0, 0, -0.8);
        press(context, server, stand, right.get(0), 12);
        press(context, server, stand, right.get(3), 10);
        // Behind you.
        Vec3 back = eye.add(along.scale(4));
        glide(context, server, 44, stand, back, stand, back);
        for (int n = 0; n < 5; n++) press(context, server, stand, right.get(n), 11);
        Vec3 door = eye.add(along.scale(33)).add(0, -0.4, 0);
        glide(context, server, 34, stand, door, stand.add(0, 0, 0.6), door);
        glide(context, server, 30, stand.add(0, 0, 0.6), door, eye.add(along.scale(35)), eye.add(along.scale(40)));
        glide(context, server, 14, eye.add(along.scale(35)), eye.add(along.scale(40)), eye.add(along.scale(36.6)), eye.add(along.scale(41)));
        glide(context, server, 90, eye.add(along.scale(36.6)), eye.add(along.scale(20)), eye.add(along.scale(36.6)), eye.add(along.scale(20)));
    }

    private static void lamps(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("time set 38600");
        BlockPos at = spot(context, server, 6);
        Direction dir = Direction.NORTH;
        server.runOnServer(s -> Structures.build(s.overworld(), memory(s), Structures.Kind.MACHINE, at, dir));
        Vec3 front = Vec3.atBottomCenterOf(at.relative(dir, -10)).add(1.5, 2.2, 0);
        cam(server, front, Vec3.atCenterOf(at).add(0, 0.6, 0));
        context.waitTicks(100);
        glide(context, server, 40, front, Vec3.atCenterOf(at).add(0, 0.6, 0), front.add(0, -0.2, -2), Vec3.atCenterOf(at).add(0, 0.6, 0));
        BlockPos[] p = get(server, s -> LampHouse.parts(memory(s)));
        Vec3 in = Vec3.atBottomCenterOf(p[6]).add(0, 1.9, 0.2);
        Vec3 floor = Vec3.atBottomCenterOf(p[2]);
        cam(server, in, floor);
        use(server, p[3], Direction.UP, ItemStack.EMPTY);
        use(server, p[0].below(), Direction.UP, new ItemStack(Items.REDSTONE));
        roll(context, server, 24);
        use(server, p[1].below(), Direction.UP, new ItemStack(Items.REDSTONE));
        roll(context, server, 16);
        // Looking the way the current should go, just for the moment of putting it down.
        Direction flow = get(server, s -> LampHouse.flow(memory(s)));
        cam(server, in, in.add(Vec3.atLowerCornerOf(flow.getUnitVec3i())).add(0, -1, -1.1));
        context.waitTicks(3);
        server.runOnServer(s -> me(s).setYRot(flow.toYRot()));
        use(server, p[2].below(), Direction.UP, new ItemStack(Items.REPEATER));
        cam(server, in, floor);
        Vec3 lamp = Vec3.atCenterOf(p[4]);
        glide(context, server, 14, in, floor, in, floor);
        glide(context, server, 50, in, floor, in, lamp);
        // Somebody saw it.
        Vec3 inside = Vec3.atBottomCenterOf(p[6].relative(dir, 3)).add(0, 1.62, 0);
        Vec3 doorway = Vec3.atBottomCenterOf(p[6].relative(dir, -8)).add(0, 1.4, 0);
        for (int t = 0; t < 400 && get(server, s -> memory(s).counter("st_machine_seen")) < 10; t++) context.waitTick();
        context.runOnClient(m -> m.options.fov().set(42));
        cam(server, inside, doorway);
        glide(context, server, 200, inside, doorway, inside, doorway);
        context.runOnClient(m -> m.options.fov().set(70));
    }

    private static void box(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("time set 41000");
        BlockPos at = spot(context, server, 3);
        Direction dir = Direction.EAST;
        server.runOnServer(s -> Structures.build(s.overworld(), memory(s), Structures.Kind.BOX, at, dir));
        BlockPos button = get(server, s -> Puzzles.boxButton(memory(s)));
        Vec3 face = Vec3.atCenterOf(button).add(0.4, 0.5, 0);
        Vec3 stand = Vec3.atCenterOf(button).add(-3.4, 0.6, 0.9);
        cam(server, stand, face);
        context.waitTicks(100);
        roll(context, server, 16);
        for (int round = 0; round < 3; round++) {
            boolean show = round != 1;
            if (round == 0) press(server, button);
            for (int t = 0; t < 400 && Puzzles.wanted() == 0; t++) {
                if (show) roll(context, server, 1);
                else context.waitTick();
            }
            int n = Puzzles.wanted();
            for (int i = 0; i < n; i++) {
                for (int t = 0; t < 40 && get(server, s -> s.overworld().getBlockState(button).getValue(ButtonBlock.POWERED)); t++) {
                    if (show) roll(context, server, 1);
                    else context.waitTick();
                }
                press(server, button);
                if (show) roll(context, server, 4);
                else context.waitTicks(4);
            }
            for (int t = 0; t < 60 && Puzzles.wanted() != 0; t++) {
                if (show) roll(context, server, 1);
                else context.waitTick();
            }
        }
        glide(context, server, 170, stand, face, stand, face);
    }

    // ---- helpers -------------------------------------------------------------------------------------

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static OriginalSteve steve(MinecraftServer s) {
        return StoryDirector.findSteve(s.overworld());
    }

    private static SteveMemory memory(MinecraftServer s) {
        return SteveMemory.get(s);
    }

    private static <T> T get(TestServerContext server, Function<MinecraftServer, T> what) {
        return server.computeOnServer(what::apply);
    }

    private static void fly(TestServerContext server) {
        server.runOnServer(s -> {
            me(s).getAbilities().flying = true;
            me(s).onUpdateAbilities();
        });
    }

    /** Level open ground, a new one every time. */
    private static BlockPos spot(ClientGameTestContext context, TestServerContext server, int radius) {
        for (int go = 0; go < 60; go++) {
            BlockPos at = get(server, s -> Relics.flatGround(s.overworld(), me(s).blockPosition(), 44, 100, radius));
            if (at != null) return at;
            context.waitTicks(5);
        }
        throw new AssertionError("no level ground here");
    }

    private static void cam(TestServerContext server, Vec3 eye, Vec3 look) {
        server.runOnServer(s -> {
            Vec3 to = look.subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z)));
            me(s).getAbilities().flying = true;
            me(s).onUpdateAbilities();
            me(s).setDeltaMovement(Vec3.ZERO);
            me(s).teleportTo(s.overworld(), eye.x, eye.y - 1.62, eye.z, Set.of(), yaw, pitch, false);
            ear = eye;
            turned = yaw;
        });
    }

    /** From here to there, softly at both ends. */
    private static void glide(ClientGameTestContext context, TestServerContext server, int ticks, Vec3 from, Vec3 look, Vec3 to, Vec3 lookTo) {
        for (int t = 1; t <= ticks; t++) {
            double f = t / (double) ticks;
            f = f * f * (3 - 2 * f);
            cam(server, from.lerp(to, f), look.lerp(lookTo, f));
            roll(context, server, 1);
        }
    }

    private static void roll(ClientGameTestContext context, TestServerContext server, int ticks) {
        rolling = true;
        FaceScenes.roll(context, ticks);
        rolling = false;
    }

    private static void say(TestServerContext server, String line) {
        server.runOnServer(s -> SteveVoice.steve(steve(s), line));
    }

    private static void use(TestServerContext server, BlockPos pos, Direction side, ItemStack with) {
        server.runOnServer(s -> {
            ServerPlayer me = me(s);
            me.setItemInHand(InteractionHand.MAIN_HAND, with.copy());
            me.gameMode.useItemOn(me, s.overworld(), me.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), side, pos, false));
            me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
    }

    private static void press(TestServerContext server, BlockPos button) {
        use(server, button, Direction.UP, ItemStack.EMPTY);
        sound(server, "minecraft:block.stone_button.click_on", 0.5, 1);
    }

    private static void press(ClientGameTestContext context, TestServerContext server, Vec3 eye, BlockPos button, int ticks) {
        for (int t = 0; t < 40 && get(server, s -> {
            BlockState b = s.overworld().getBlockState(button);
            return b.is(Blocks.STONE_BUTTON) && b.getValue(ButtonBlock.POWERED);
        }); t++) context.waitTick();
        cam(server, eye, Vec3.atCenterOf(button).add(0, 0.45, 0));
        roll(context, server, 5);
        press(server, button);
        roll(context, server, ticks);
    }

    /** What you do yourself the server doesn't play back to you. */
    private static void sound(TestServerContext server, String id, double volume, double pitch) {
        HEARD.add(String.format(Locale.ROOT, "%d %s %.2f %.2f 0 0", FaceScenes.frame(), id, volume, pitch));
    }

    /** Writes down every sound the server sends, and whose voice says what, with the picture it belongs to. */
    private static void listen(ClientGameTestContext context) {
        context.runOnClient(m -> {
            try {
                var field = Connection.class.getDeclaredField("channel");
                field.setAccessible(true);
                Channel channel = (Channel) field.get(Minecraft.getInstance().getConnection().getConnection());
                channel.pipeline().addBefore("packet_handler", "film", new ChannelInboundHandlerAdapter() {
                    @Override
                    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                        if (rolling) hear(msg);
                        super.channelRead(ctx, msg);
                    }
                });
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static void hear(Object msg) {
        if (msg instanceof ClientboundBundlePacket bundle) {
            for (Object inner : bundle.subPackets()) hear(inner);
        } else if (msg instanceof ClientboundSoundPacket p) {
            Vec3 to = new Vec3(p.getX(), p.getY(), p.getZ()).subtract(ear);
            double side = Math.sin(Math.toRadians(Math.toDegrees(Math.atan2(-to.x, to.z)) - turned));
            HEARD.add(String.format(Locale.ROOT, "%d %s %.2f %.2f %.1f %.2f", FaceScenes.frame(), p.getSound().value().location(), p.getVolume(), p.getPitch(), to.length(), side));
        } else if (msg instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof SpeechPayload line) {
            HEARD.add(String.format(Locale.ROOT, "%d VOICE %s 1 0 0", FaceScenes.frame(), line.voice()));
            LeftBehind.LOGGER.info("[film] {} says: {} ({})", line.speaker(), line.text(), line.voice());
        }
    }
}
