package dev.leftbehind.client.face;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.leftbehind.client.render.PersonModel;
import dev.leftbehind.client.render.PersonRenderState;
import dev.leftbehind.client.render.SteveRenderState;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * Draws the living face over the front of his head: a flat square just in front of the skin's face, turned with the
 * head, lit like the rest of him.
 */
public class FaceLayer extends RenderLayer<PersonRenderState, PersonModel> {
    private final FaceModel face;

    public FaceLayer(RenderLayerParent<PersonRenderState, PersonModel> parent) {
        super(parent);
        this.face = new FaceModel(parent.getModel());
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, PersonRenderState state, float yRot, float xRot) {
        if (!(state instanceof SteveRenderState s) || s.faceTexture == null || state.isInvisible) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
        collector.order(1).submitModel(face, state, poseStack, RenderTypes.entityCutout(s.faceTexture), lightCoords, overlay, state.outlineColor);
    }

    /** Only a head with a face on it, posed like the body's head. */
    static class FaceModel extends Model<PersonRenderState> {
        private final PersonModel body;
        private final ModelPart head;

        FaceModel(PersonModel body) {
            super(mesh().bakeRoot(), RenderTypes::entityCutout);
            this.body = body;
            this.head = root.getChild("head");
        }

        private static LayerDefinition mesh() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
            // Only the front of a box with no depth: its back would lie in the same place, mirrored, and flicker through.
            head.addOrReplaceChild("face", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.1F, 8.0F, 8.0F, 0.0F, java.util.Set.of(net.minecraft.core.Direction.NORTH)), PartPose.ZERO);
            return LayerDefinition.create(mesh, 8, 8);
        }

        @Override
        public void setupAnim(PersonRenderState state) {
            super.setupAnim(state);
            body.setupAnim(state);
            head.loadPose(body.head.storePose());
            head.xScale = body.head.xScale;
            head.yScale = body.head.yScale;
            head.zScale = body.head.zScale;
            head.visible = body.head.visible;
        }
    }
}
