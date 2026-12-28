package dev.crumble.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;

/** How something breaks. */
enum Material {
    //    pieces, along the grain, thrown, bounce, dust
    STONE(26, 1.0F, 0.140F, 0.34F, 0.75F),
    WOOD(24, 0.26F, 0.145F, 0.36F, 0.22F),
    EARTH(32, 1.0F, 0.100F, 0.08F, 0.55F),
    GRAINS(64, 1.0F, 0.085F, 0.04F, 0.95F),
    SOFT(12, 1.0F, 0.080F, 0.22F, 0.12F),
    METAL(14, 1.0F, 0.120F, 0.42F, 0.10F),
    GLASS(0, 1.0F, 0.120F, 0.25F, 0.0F),
    LEAVES(0, 1.0F, 0.060F, 0.0F, 0.0F),
    PLANT(0, 1.0F, 0.050F, 0.0F, 0.0F);

    final int pieces;
    final float grain, thrown, bounce, dust;

    Material(int pieces, float grain, float thrown, float bounce, float dust) {
        this.pieces = pieces;
        this.grain = grain;
        this.thrown = thrown;
        this.bounce = bounce;
        this.dust = dust;
    }

    boolean flakes() {
        return this == LEAVES || this == PLANT;
    }

    boolean floats() {
        return this == WOOD || flakes() || this == SOFT;
    }

    static Material of(ClientLevel level, BlockPos pos, BlockState s) {
        SoundType sound = s.getSoundType();
        if (s.getBlock() instanceof LeavesBlock || s.is(BlockTags.LEAVES)) return LEAVES;
        if (s.getCollisionShape(level, pos).isEmpty() && !s.is(BlockTags.BUTTONS) && !s.is(BlockTags.PRESSURE_PLATES) && !s.is(BlockTags.ALL_SIGNS)) return PLANT;
        if (sound == SoundType.GLASS || s.getBlock() instanceof TransparentBlock || s.getBlock() instanceof IronBarsBlock && sound == SoundType.GLASS) return GLASS;
        if (s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.getBlock() instanceof ConcretePowderBlock || sound == SoundType.SAND || sound == SoundType.SNOW || sound == SoundType.SOUL_SAND) return GRAINS;
        if (s.is(BlockTags.MINEABLE_WITH_AXE)) return WOOD;
        if (sound == SoundType.WOOL || sound == SoundType.HONEY_BLOCK || sound == SoundType.SLIME_BLOCK || sound == SoundType.MOSS || sound == SoundType.SPONGE) return SOFT;
        if (sound == SoundType.METAL || sound == SoundType.COPPER || sound == SoundType.ANVIL || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.CHAIN || sound == SoundType.LANTERN) return METAL;
        if (s.is(BlockTags.MINEABLE_WITH_SHOVEL)) return EARTH;
        if (sound == SoundType.GRASS) return PLANT;
        return STONE;
    }
}
