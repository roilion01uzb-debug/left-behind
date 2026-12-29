package dev.leftbehind.registry;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.Remnant;
import dev.leftbehind.entity.dream.Amberwing;
import dev.leftbehind.entity.dream.Bramblefox;
import dev.leftbehind.entity.dream.Burrower;
import dev.leftbehind.entity.dream.Cairn;
import dev.leftbehind.entity.dream.HollowOwl;
import dev.leftbehind.entity.dream.Mossback;
import dev.leftbehind.entity.dream.Stoneback;
import dev.leftbehind.entity.dream.Thornboar;
import dev.leftbehind.entity.dream.Witness;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    public static final EntityType<OriginalSteve> ORIGINAL_STEVE = register("original_steve",
            EntityType.Builder.<OriginalSteve>of(OriginalSteve::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).eyeHeight(1.62F).vehicleAttachment(net.minecraft.world.entity.Avatar.DEFAULT_VEHICLE_ATTACHMENT).clientTrackingRange(10));

    public static final EntityType<Herobrine> HEROBRINE = register("herobrine",
            EntityType.Builder.<Herobrine>of(Herobrine::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).eyeHeight(1.62F).vehicleAttachment(net.minecraft.world.entity.Avatar.DEFAULT_VEHICLE_ATTACHMENT).clientTrackingRange(10).fireImmune());

    public static final EntityType<Remnant> REMNANT = register("remnant",
            EntityType.Builder.<Remnant>of(Remnant::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).eyeHeight(1.62F).vehicleAttachment(net.minecraft.world.entity.Avatar.DEFAULT_VEHICLE_ATTACHMENT).clientTrackingRange(10).fireImmune());

    // The creatures of the World That Left Behind.
    public static final EntityType<Mossback> MOSSBACK = register("mossback",
            EntityType.Builder.<Mossback>of(Mossback::new, MobCategory.CREATURE).sized(0.7F, 1.3F).clientTrackingRange(8));
    public static final EntityType<Stoneback> STONEBACK = register("stoneback",
            EntityType.Builder.<Stoneback>of(Stoneback::new, MobCategory.CREATURE).sized(1.0F, 0.8F).clientTrackingRange(8));
    public static final EntityType<Amberwing> AMBERWING = register("amberwing",
            EntityType.Builder.<Amberwing>of(Amberwing::new, MobCategory.AMBIENT).sized(0.5F, 0.4F).clientTrackingRange(8));
    public static final EntityType<Bramblefox> BRAMBLEFOX = register("bramblefox",
            EntityType.Builder.<Bramblefox>of(Bramblefox::new, MobCategory.CREATURE).sized(0.6F, 0.6F).clientTrackingRange(8));
    public static final EntityType<Cairn> CAIRN = register("cairn",
            EntityType.Builder.<Cairn>of(Cairn::new, MobCategory.MONSTER).sized(1.4F, 2.4F).clientTrackingRange(10));
    public static final EntityType<Burrower> BURROWER = register("burrower",
            EntityType.Builder.<Burrower>of(Burrower::new, MobCategory.MONSTER).sized(1.1F, 0.7F).clientTrackingRange(8));
    public static final EntityType<Witness> WITNESS = register("witness",
            EntityType.Builder.<Witness>of(Witness::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).vehicleAttachment(net.minecraft.world.entity.Avatar.DEFAULT_VEHICLE_ATTACHMENT).clientTrackingRange(10).fireImmune());
    public static final EntityType<Thornboar> THORNBOAR = register("thornboar",
            EntityType.Builder.<Thornboar>of(Thornboar::new, MobCategory.CREATURE).sized(1.0F, 0.95F).clientTrackingRange(10));
    public static final EntityType<HollowOwl> HOLLOW_OWL = register("hollow_owl",
            EntityType.Builder.<HollowOwl>of(HollowOwl::new, MobCategory.MONSTER).sized(0.9F, 1.1F).clientTrackingRange(10));

    /** Alex, who walks up from the hill in the True ending. */
    public static final EntityType<dev.leftbehind.entity.Alex> ALEX = register("alex",
            EntityType.Builder.<dev.leftbehind.entity.Alex>of(dev.leftbehind.entity.Alex::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).eyeHeight(1.62F).vehicleAttachment(net.minecraft.world.entity.Avatar.DEFAULT_VEHICLE_ATTACHMENT).clientTrackingRange(10));

    private ModEntities() {}

    private static <T extends net.minecraft.world.entity.Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    public static void init() {
        FabricDefaultAttributeRegistry.register(ORIGINAL_STEVE, OriginalSteve.createAttributes());
        FabricDefaultAttributeRegistry.register(HEROBRINE, Herobrine.createAttributes());
        FabricDefaultAttributeRegistry.register(REMNANT, Remnant.createAttributes());
        FabricDefaultAttributeRegistry.register(MOSSBACK, Mossback.createAttributes());
        FabricDefaultAttributeRegistry.register(STONEBACK, Stoneback.createAttributes());
        FabricDefaultAttributeRegistry.register(AMBERWING, Amberwing.createAttributes());
        FabricDefaultAttributeRegistry.register(BRAMBLEFOX, Bramblefox.createAttributes());
        FabricDefaultAttributeRegistry.register(CAIRN, Cairn.createAttributes());
        FabricDefaultAttributeRegistry.register(BURROWER, Burrower.createAttributes());
        FabricDefaultAttributeRegistry.register(THORNBOAR, Thornboar.createAttributes());
        FabricDefaultAttributeRegistry.register(HOLLOW_OWL, HollowOwl.createAttributes());
        FabricDefaultAttributeRegistry.register(WITNESS, Witness.createAttributes());
        FabricDefaultAttributeRegistry.register(ALEX, dev.leftbehind.entity.Alex.createAttributes());
    }
}
