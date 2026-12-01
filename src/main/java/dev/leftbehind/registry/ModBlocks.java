package dev.leftbehind.registry;

import dev.leftbehind.LeftBehind;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffects;
import dev.leftbehind.block.ChalkMarkBlock;
import dev.leftbehind.block.OldMapBlock;
import dev.leftbehind.block.SeizedLockBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LanternBlock;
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

    /** A lantern with honeycomb in the glass. Its light is the colour of amberwings, and he can't put it out. */
    public static final Block AMBER_LANTERN = register("amber_lantern", new LanternBlock(props("amber_lantern")
            .mapColor(MapColor.COLOR_ORANGE).forceSolidOn().strength(3.5F).sound(SoundType.LANTERN)
            .lightLevel(state -> 11).noOcclusion().pushReaction(PushReaction.POPPED)));
    /** A chalk arrow on the ground. */
    public static final Block CHALK_MARK = register("chalk_mark", new ChalkMarkBlock(props("chalk_mark")
            .mapColor(MapColor.SNOW).noCollision().instabreak().sound(SoundType.CALCITE).pushReaction(PushReaction.POPPED)));
    /** A lock rusted solid. Only an old gear moves it. */
    public static final Block SEIZED_LOCK = register("seized_lock", new SeizedLockBlock(props("seized_lock")
            .mapColor(MapColor.COLOR_BROWN).strength(-1.0F, 3600000.0F).noLootTable().sound(SoundType.COPPER)
            .pushReaction(PushReaction.IMMOVEABLE)));
    /** An old map pinned to the wall. Each one shows a smaller world. */
    public static final Block OLD_MAP = register("old_map", new OldMapBlock(props("old_map")
            .mapColor(MapColor.WOOL).noCollision().strength(0.3F).sound(SoundType.WOOL).pushReaction(PushReaction.POPPED)));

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
