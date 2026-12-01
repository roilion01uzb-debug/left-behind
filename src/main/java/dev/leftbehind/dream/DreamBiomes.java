package dev.leftbehind.dream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** One biome for each of the four regions, split by the walls along the axes. */
public final class DreamBiomes extends BiomeSource implements BiomeResolver {
    public static final MapCodec<DreamBiomes> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Biome.CODEC.fieldOf("paradise").forGetter(s -> s.paradise),
            Biome.CODEC.fieldOf("woods").forGetter(s -> s.woods),
            Biome.CODEC.fieldOf("hell").forGetter(s -> s.hell),
            Biome.CODEC.fieldOf("remains").forGetter(s -> s.remains)
    ).apply(i, i.stable(DreamBiomes::new)));

    private final Holder<Biome> paradise;
    private final Holder<Biome> woods;
    private final Holder<Biome> hell;
    private final Holder<Biome> remains;

    public DreamBiomes(Holder<Biome> paradise, Holder<Biome> woods, Holder<Biome> hell, Holder<Biome> remains) {
        this.paradise = paradise;
        this.woods = woods;
        this.hell = hell;
        this.remains = remains;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.of(paradise, woods, hell, remains);
    }

    @Override
    public BiomeResolver createResolver(Climate.Sampler sampler) {
        return this;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        int x = QuartPos.toBlock(quartX) + 2;
        int z = QuartPos.toBlock(quartZ) + 2;
        return switch (DreamWorld.region(x, z)) {
            case PARADISE -> paradise;
            case WOODS -> woods;
            case HELL -> hell;
            case REMAINS -> remains;
        };
    }
}
