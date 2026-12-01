package dev.leftbehind.client.render.creature;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.render.creature.CreatureModels.AmberwingModel;
import dev.leftbehind.client.render.creature.CreatureModels.BramblefoxModel;
import dev.leftbehind.client.render.creature.CreatureModels.BurrowerModel;
import dev.leftbehind.client.render.creature.CreatureModels.CairnModel;
import dev.leftbehind.client.render.creature.CreatureModels.HollowOwlModel;
import dev.leftbehind.client.render.creature.CreatureModels.MossbackModel;
import dev.leftbehind.client.render.creature.CreatureModels.StonebackModel;
import dev.leftbehind.client.render.creature.CreatureModels.ThornboarModel;
import dev.leftbehind.entity.dream.DreamCreature;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import dev.leftbehind.registry.ModEntities;

/** Registers the shapes and renderers of the eight dream creatures. */
public final class Creatures {
    private Creatures() {}

    public static void register() {
        add(ModEntities.MOSSBACK, "mossback", MossbackModel::new, 0.5F, 1.0F, false, false);
        add(ModEntities.STONEBACK, "stoneback", StonebackModel::new, 0.7F, 1.0F, false, false);
        add(ModEntities.AMBERWING, "amberwing", AmberwingModel::new, 0.15F, 1.0F, true, false);
        add(ModEntities.BRAMBLEFOX, "bramblefox", BramblefoxModel::new, 0.4F, 1.0F, false, true);
        add(ModEntities.CAIRN, "cairn", CairnModel::new, 1.1F, 1.0F, false, false);
        add(ModEntities.BURROWER, "burrower", BurrowerModel::new, 0.7F, 1.0F, false, false);
        add(ModEntities.THORNBOAR, "thornboar", ThornboarModel::new, 0.7F, 1.0F, false, false);
        add(ModEntities.HOLLOW_OWL, "hollow_owl", HollowOwlModel::new, 0.5F, 1.0F, false, false);
    }

    private static <T extends Mob & DreamCreature> void add(EntityType<T> type, String name, Function<ModelPart, CreatureModel> model,
                                                            float shadow, float size, boolean glow, boolean mouth) {
        ModelLayerLocation layer = new ModelLayerLocation(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, name), "main");
        ModelLayerRegistry.registerModelLayer(layer, () -> Geo.layer(name));
        EntityRendererRegistry.register(type, context -> {
            CreatureRenderer<T> renderer = new CreatureRenderer<>(context, model.apply(context.bakeLayer(layer)), name, shadow, size);
            if (glow) renderer.with(CreatureRenderer.AmberGlow::new);
            if (mouth) renderer.with(CreatureRenderer.HeldInMouth::new);
            return renderer;
        });
    }
}
