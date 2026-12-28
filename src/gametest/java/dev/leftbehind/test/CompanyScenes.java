package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Observation;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * An ordinary afternoon with Steve (LB_QUICK=company), in a real world: you chop, build, craft, look at your things, open
 * chests, get hurt and kill a cow, over and over, and never say a word to him. Counts what he says and what he says twice.
 * LB_COMPANY_MINUTES (15), LB_SEED for another world, LB_COMPANY=count only counts and doesn't judge.
 */
final class CompanyScenes {
    private CompanyScenes() {}

    private static final Map<String, Integer> SAID = new HashMap<>();
    private static int lines;
    private static int tick = -1;
    private static BlockPos chest;

    private static final Item[] MADE = {Items.STICK, Items.CRAFTING_TABLE, Items.WOODEN_SWORD, Items.WOODEN_HOE, Items.TORCH, Items.CHEST,
            Items.FURNACE, Items.STONE_PICKAXE, Items.BREAD, Items.OAK_BOAT, Items.LADDER, Items.BUCKET, Items.SHEARS, Items.BOWL};
    private static final Item[] HELD = {Items.CLOCK, Items.WOODEN_SWORD, Items.DIAMOND_HOE, Items.MUSIC_DISC_CAT, Items.BOW, Items.GOLDEN_PICKAXE,
            Items.LEAD, Items.TNT, Items.FISHING_ROD, Items.ROTTEN_FLESH, Items.MAP, Items.LAVA_BUCKET, Items.SPYGLASS, Items.COPPER_PICKAXE, Items.MACE};
    private static final ItemStack[][] STORED = {
            {new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64)},
            {new ItemStack(Items.CARROT, 1)},
            {},
            {new ItemStack(Items.TNT, 32), new ItemStack(Items.BREAD, 12)},
            {new ItemStack(Items.DIAMOND, 9), new ItemStack(Items.STICK, 3)},
            {new ItemStack(Items.ROTTEN_FLESH, 40), new ItemStack(Items.BONE, 33)}};

    static void run(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("gamerule keep_inventory true");
        server.runCommand("time set 2000");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        context.waitTicks(20);
        server.runOnServer(s -> {
            SteveMemory.get(s).setCounter("steve_age", 20 * 60 * 30);
            ServerPlayer you = me(s);
            chest = ground(s.overworld(), you.blockPosition().offset(3, 0, 0));
            s.overworld().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            SteveVoice.RECENT.clear();
        });
        // Nobody looks at the pictures: a small view makes the afternoon pass faster.
        context.runOnClient(c -> c.options.renderDistance().set(2));
        int total = 1200 * Integer.parseInt(System.getenv().getOrDefault("LB_COMPANY_MINUTES", "15"));
        ServerTickEvents.END_SERVER_TICK.register(CompanyScenes::second);
        tick = 0;
        for (int waited = 0; tick < total && waited < 20 * 60 * 25; waited += 20) context.waitTicks(20);
        int minutes = Math.max(1, tick / 1200);
        tick = -1;
        long twice = SAID.values().stream().filter(n -> n > 1).count();
        log("{} lines in {} minutes ({} a minute), {} of them more than once: {}", lines, minutes, String.format("%.1f", lines / (double) minutes), twice,
                SAID.entrySet().stream().filter(e -> e.getValue() > 1).map(e -> e.getValue() + "x " + e.getKey()).toList());
        context.takeScreenshot("company_end");
        if ("count".equals(System.getenv("LB_COMPANY"))) return;
        if (lines > minutes) throw new AssertionError("He talks too much: " + lines + " lines in " + minutes + " minutes");
        if (twice > 0) throw new AssertionError("He repeats himself: " + SAID);
    }

    private static void log(String what, Object... args) {
        LeftBehind.LOGGER.info("[company] " + what, args);
    }

    private static ServerPlayer me(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static BlockPos ground(ServerLevel level, BlockPos at) {
        return new BlockPos(at.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), at.getZ());
    }

    private static void second(MinecraftServer s) {
        if (tick < 0) return;
        int t = tick++;
        ServerLevel level = s.overworld();
        for (String line; (line = SteveVoice.RECENT.pollFirst()) != null; ) {
            if (!line.startsWith("Steve: ")) continue;
            lines++;
            SAID.merge(line.substring(7), 1, Integer::sum);
            log("{}:{} {}", t / 1200, String.format("%02d", t / 20 % 60), line.substring(7));
        }
        if (s.getPlayerList().getPlayers().isEmpty()) return;
        ServerPlayer you = me(s);
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (!you.isAlive()) {
            // Someone who died gets up again, near him.
            you.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            return;
        }
        if (steve == null) return;
        if (you.isInWall()) you.teleportTo(you.getX(), ground(level, you.blockPosition()).getY(), you.getZ());
        int minute = t / 1200, in = t % 1200;
        // You go about your day where he can see you.
        if (in == 0) {
            you.setHealth(20f);
            you.getFoodData().setFoodLevel(20);
            if (steve.distanceToSqr(you) > 14 * 14) {
                BlockPos by = ground(level, you.blockPosition().offset(2, 0, 2));
                steve.teleportTo(by.getX() + 0.5, by.getY(), by.getZ() + 0.5);
            }
        }
        if (in < 240 && in % 60 == 20) chop(level, you);
        if (in >= 240 && in < 480 && in % 40 == 0) {
            Item block = in == 240 ? Items.TORCH : minute == 1 && in == 280 ? Items.CRAFTING_TABLE : minute == 2 && in == 280 ? Items.OAK_DOOR
                    : minute == 3 && in == 280 ? Items.GLASS : Items.OAK_PLANKS;
            place(level, you, new ItemStack(block), in / 40 - 6);
        }
        if (in == 500 || in == 560) Observation.crafted(you, new ItemStack(MADE[(minute * 2 + (in == 560 ? 1 : 0)) % MADE.length]), 1);
        if (in >= 600 && in < 780 && in % 90 == 60) you.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HELD[(minute * 2 + in / 90) % HELD.length]));
        if (in == 790) {
            if (level.getBlockEntity(chest) instanceof ChestBlockEntity c) {
                c.clearContent();
                ItemStack[] stored = STORED[minute % STORED.length];
                for (int i = 0; i < stored.length; i++) c.setItem(i * 3 % 27, stored[i].copy());
            }
            BlockPos by = ground(level, chest.offset(0, 0, 2));
            you.teleportTo(by.getX() + 0.5, by.getY(), by.getZ() + 0.5);
            if (steve.distanceToSqr(you) > 6 * 6) steve.teleportTo(chest.getX() + 2.5, ground(level, chest.offset(2, 0, 1)).getY(), chest.getZ() + 1.5);
        }
        if (in == 800) {
            you.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            you.gameMode.useItemOn(you, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
        }
        if (in == 880) you.closeContainer();
        if (in == 920) you.setHealth(20f);
        if (in == 920 && minute % 3 == 1) you.hurtServer(level, level.damageSources().fall(), 15f);
        if (in == 960 && minute % 4 == 2) {
            Animal cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            cow.setPos(you.position().add(1, 0, 1));
            level.addFreshEntity(cow);
            cow.hurtServer(level, level.damageSources().playerAttack(you), 50f);
        }
        if (in == 980 && minute % 4 == 3) {
            Monster zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            zombie.setPos(you.position().subtract(you.getLookAngle().multiply(6, 0, 6)).add(0, 1, 0));
            level.addFreshEntity(zombie);
        }
        if (in == 1100) for (Monster m : level.getEntitiesOfClass(Monster.class, you.getBoundingBox().inflate(40))) m.hurtServer(level, level.damageSources().playerAttack(you), 100f);
    }

    private static void chop(ServerLevel level, ServerPlayer you) {
        for (BlockPos p : BlockPos.betweenClosed(you.blockPosition().offset(-16, -3, -16), you.blockPosition().offset(16, 8, 16))) {
            if (!level.getBlockState(p).is(BlockTags.LOGS)) continue;
            BlockPos log = p.immutable();
            BlockPos by = ground(level, log.offset(1, 0, 1));
            you.teleportTo(by.getX() + 0.5, by.getY(), by.getZ() + 0.5);
            you.gameMode.destroyBlock(log);
            HonestHands.anew(); // that was you, not him
            return;
        }
    }

    private static void place(ServerLevel level, ServerPlayer you, ItemStack stack, int n) {
        BlockPos at = ground(level, you.blockPosition().offset(2, 0, n - 2)).below();
        you.setItemInHand(InteractionHand.MAIN_HAND, stack);
        you.gameMode.useItemOn(you, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false));
        HonestHands.anew();
    }
}
