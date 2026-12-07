package com.assetsadditions.azurelib.layer;

import com.assetsadditions.azurelib.PackBonesAz;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.layer.AzRenderLayer;

/** Last layer of a renderer: the render is over, so the bones changed by {@link PackBonesAz} are put back (the model is shared and must never stay modified) */
public class PackBonesAzLayer<K, T> implements AzRenderLayer<K, T> {
	@Override
	public void preRender(AzRendererPipelineContext<K, T> context) {}

	@Override
	public void renderForBone(AzRendererPipelineContext<K, T> context, AzBone bone) {}

	@Override
	public boolean sortsTranslucency() {
		return false;
	}

	@Override
	public void render(AzRendererPipelineContext<K, T> context) {
		PackBonesAz.end();
	}
}
