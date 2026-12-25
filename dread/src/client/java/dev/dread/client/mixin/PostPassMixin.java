package dev.dread.client.mixin;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.dread.client.DreadPost;
import java.util.Map;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Post effect uniforms are fixed in their JSON; Dread's change every frame, so its block is replaced each time. */
@Mixin(PostPass.class)
public abstract class PostPassMixin {
    @Shadow
    @Final
    private String name;
    @Shadow
    @Final
    private Map<String, GpuBuffer> customUniforms;

    @Inject(method = "addToFrame", at = @At("HEAD"))
    private void dread$uniforms(FrameGraphBuilder frame, Map<Identifier, ResourceHandle<RenderTarget>> targets, GpuBufferSlice shaderOrthoMatrix, CallbackInfo ci) {
        if (!this.customUniforms.containsKey(DreadPost.BLOCK)) return;
        GpuBuffer old = this.customUniforms.put(DreadPost.BLOCK, DreadPost.buffer(this.name + " / " + DreadPost.BLOCK));
        if (old != null) old.close();
    }
}
