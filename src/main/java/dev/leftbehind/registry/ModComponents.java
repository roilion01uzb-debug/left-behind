package dev.leftbehind.registry;

import com.mojang.serialization.Codec;
import dev.leftbehind.LeftBehind;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;

/** The mod's own item data. */
public final class ModComponents {
    /** Beast Boy's field map: the places in the dream that have been found, by id. */
    public static final DataComponentType<List<String>> FOUND_PLACES = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "found_places"),
            DataComponentType.<List<String>>builder().persistent(Codec.STRING.listOf())
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list())).build());

    private ModComponents() {}

    public static void init() {}
}
