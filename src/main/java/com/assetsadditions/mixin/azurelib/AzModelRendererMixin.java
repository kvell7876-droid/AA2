package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.azurelib.PackBonesAz;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.render.AzModelRenderer;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells {@link PackBonesAz} when a pass of a model starts and when its first bone is about to be drawn, which is after AzureLib has played the animations
 * (the armor, item, mob and block model renderers all do that before calling the base {@code render}); that is the moment to change bones
 */
@Mixin(value = AzModelRenderer.class, remap = false)
public abstract class AzModelRendererMixin<K, T> {
	@Inject(method = "render(Lmod/azure/azurelib/common/render/AzRendererPipelineContext;Z)V", at = @At("HEAD"))
	private void packfx$begin(AzRendererPipelineContext<K, T> context, boolean isReRender, CallbackInfo ci) {
		PackBonesAz.begin(context, isReRender);
	}

	@Inject(method = "renderRecursively(Lmod/azure/azurelib/common/render/AzRendererPipelineContext;Lmod/azure/azurelib/common/model/AzBone;Z)V", at = @At("HEAD"))
	private void packfx$beforeBones(AzRendererPipelineContext<K, T> context, AzBone bone, boolean isReRender, CallbackInfo ci) {
		PackBonesAz.beforeBones(context);
		PackBonesAz.visit(bone);
	}

	@Inject(method = "renderCubesOfBone(Lmod/azure/azurelib/common/render/AzRendererPipelineContext;Lmod/azure/azurelib/common/model/AzBone;)V", at = @At("HEAD"))
	private void packfx$cubes(AzRendererPipelineContext<K, T> context, AzBone bone, CallbackInfo ci) {
		PackBonesAz.cubesDrawn(context, bone);
	}

	@Inject(method = "renderChildBones(Lmod/azure/azurelib/common/render/AzRendererPipelineContext;Lmod/azure/azurelib/common/model/AzBone;Z)V", at = @At("HEAD"))
	private void packfx$children(AzRendererPipelineContext<K, T> context, AzBone bone, boolean isReRender, CallbackInfo ci) {
		PackBonesAz.children(bone);
	}
}
