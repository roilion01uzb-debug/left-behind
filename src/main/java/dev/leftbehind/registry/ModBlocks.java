package dev.leftbehind.registry;

import dev.leftbehind.LeftBehind;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** The mod's blocks. */
public final class ModBlocks {
    /**
     * The old rose: the flower the world had before the poppy took its place. It doesn't grow anywhere now, except
     * where Rana left it. Given to Steve, it brings back something good.
     */
    public static final Block OLD_ROSE = register("old_rose", new FlowerBlock(MobEffects.REGENERATION, 4.0F, props("old_rose")
            .mapColor(MapColor.COLOR_RED).noCollision().instabreak().sound(SoundType.GRASS)
            .offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.POPPED)));
    public static final Block POTTED_OLD_ROSE = register("potted_old_rose", new FlowerPotBlock(OLD_ROSE, props("potted_old_rose")
            .instabreak().noOcclusion().pushReaction(PushReaction.POPPED)));

    private ModBlocks() {}

    private static BlockBehaviour.Properties props(String name) {
        return BlockBehaviour.Properties.of().setId(key(name));
    }

    private static ResourceKey<Block> key(String name) {
        return ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, name));
    }

    private static Block register(String name, Block block) {
        return Registry.register(BuiltInRegistries.BLOCK, key(name), block);
    }

    /** Loads the class (a flower pot takes the rose on its own: the potted block registers itself). */
    public static void init() {}
}
