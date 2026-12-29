package dev.crumble.client;

import dev.crumble.Config;
import dev.crumble.FellPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class CrumbleClient implements ClientModInitializer {
    private static Object level;
    private static boolean openSettings;
    private static BlockPos lastHit;
    private static Direction lastSide;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(FellPayload.TYPE, (payload, context) -> context.client().execute(() -> FallingTrees.start(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(CrumbleClient::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            FallingTrees.submit(context);
            Pieces.submit(context);
            Dust.submit(context);
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> dispatcher.register(ClientCommands.literal("crumble").executes(ctx -> {
            openSettings = true;                                                                         // once the chat is closed
            return 1;
        })));
    }

    private static void tick(Minecraft mc) {
        if (mc.level != level) {
            level = mc.level;
            Pieces.clear();
            Dust.clear();
            FallingTrees.clear();
        }
        if (mc.level == null) return;
        if (openSettings && mc.gui.screen() == null) {
            openSettings = false;
            mc.gui.setScreen(new SettingsScreen(null));
        }
        if (mc.isPaused()) return;
        Pieces.tick(mc);
        Dust.tick();
        FallingTrees.tick(mc);
    }

    /** Glass, trees and leaves each have their own switch, the rest has one together. */
    private static boolean wanted(Minecraft mc, BlockPos pos, BlockState state) {
        Material m = Material.of(mc.level, pos, state);
        if (m == Material.GLASS) return Config.glass;
        if (m == Material.LEAVES) return Config.leaves;
        return state.is(net.minecraft.tags.BlockTags.LOGS) ? Config.treesFall : Config.others;
    }

    /** @return whether Crumble shows it, so that the game's own particles are not needed */
    public static boolean broken(BlockPos pos, BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || state.isAir() || !state.shouldSpawnTerrainParticles()) return false;
        if (!wanted(mc, pos, state)) return false;
        if (Config.dust) Dust.cloud(mc, pos, state, 1.0F);
        if (!Config.pieces || state.getRenderShape() == RenderShape.INVISIBLE) return false;
        Direction side = pos.equals(lastHit) ? lastSide : mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos) ? hit.getDirection() : null;
        Pieces.shatter(mc, pos, state, side, 1.0F);
        return true;
    }

    /** One tick of digging at a block. swing: the ones with the sound, which are the real blows. */
    public static boolean hit(BlockPos pos, Direction side, BlockState state, boolean swing) {
        lastHit = pos;
        lastSide = side;
        Minecraft mc = Minecraft.getInstance();
        if (!Config.chips || !wanted(mc, pos, state)) return false;
        AABB box = state.getShape(mc.level, pos).isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : state.getShape(mc.level, pos).bounds();
        Vec3 at;
        if (mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos) && hit.getDirection() == side) at = hit.getLocation();
        else {
            var r = Pieces.RANDOM;
            Vec3 in = new Vec3(box.minX + box.getXsize() * r.nextDouble(), box.minY + box.getYsize() * r.nextDouble(), box.minZ + box.getZsize() * r.nextDouble());
            at = new Vec3(side.getStepX() == 0 ? in.x : side.getStepX() > 0 ? box.maxX : box.minX, side.getStepY() == 0 ? in.y : side.getStepY() > 0 ? box.maxY : box.minY,
                    side.getStepZ() == 0 ? in.z : side.getStepZ() > 0 ? box.maxZ : box.minZ).add(pos.getX(), pos.getY(), pos.getZ());
        }
        float n = (swing ? 4.0F : 0.7F) * Pieces.much();
        Pieces.chip(pos, state, side, at, (int) (n + Pieces.RANDOM.nextFloat()));
        Material m = Material.of(mc.level, pos, state);
        if (swing && Config.dust && m.dust > 0.05F) {
            Skin skin = Skin.of(state);
            Vec3 out = new Vec3(side.getStepX(), side.getStepY(), side.getStepZ());
            Dust.puff(at.add(out.scale(0.08)), out.scale(0.022).add(0, 0.006, 0), 0.16F + 0.12F * m.dust, 12 + Pieces.RANDOM.nextInt(8), 0.20F + 0.35F * m.dust,
                    net.minecraft.util.ARGB.multiply(skin.dust, skin.colour(skin.insideTint, pos, true)));
        }
        return true;
    }
}
