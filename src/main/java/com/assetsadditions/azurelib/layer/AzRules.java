package com.assetsadditions.azurelib.layer;

import com.assetsadditions.core.NearGlow;
import com.assetsadditions.core.PackFxConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.AzArmorRendererPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** What the AzureLib layers share: who a rule is about, and an extra pass of the model with another render type */
final class AzRules {
	private AzRules() {}

	/** @return Whether the dynamic (rule driven) textures are not to be drawn for this: they are turned off for armor stands in the settings */
	static boolean skipDynamic(AzRendererPipelineContext<?, ?> context) {
		return !PackFxConfig.rulesOnStands() && context.rendererPipeline() instanceof AzArmorRendererPipeline && context.currentEntity() instanceof net.minecraft.world.entity.decoration.ArmorStand;
	}

	/** Finds who a rule is about (the mob itself, the wearer of the armor, the player holding the item, the block) and asks the rule for its value */
	static float factor(NearGlow.Rule rule, AzRendererPipelineContext<?, ?> context) {
		final Object animatable = context.animatable();

		if (animatable instanceof BlockEntity block)
			return NearGlow.factor(rule, block, Vec3.atCenterOf(block.getBlockPos()), null);

		final Entity holder = animatable instanceof Entity entity ? entity : context.currentEntity() != null ? context.currentEntity() : Minecraft.getInstance().player;

		return holder == null ? 1f : NearGlow.factor(rule, holder);
	}

	/** The fade with the distance of the mob or the wearer (1 for things that are not entities) */
	static float fade(AzRendererPipelineContext<?, ?> context) {
		final Object animatable = context.animatable();
		final Entity entity = animatable instanceof Entity e ? e : context.currentEntity();

		return entity == null ? 1f : PackFxConfig.fade(entity);
	}

	static boolean invisible(AzRendererPipelineContext<?, ?> context) {
		final Object animatable = context.animatable();

		return animatable instanceof Entity entity && entity.isInvisible();
	}

	/** GUI previews (inventory screens, etc.) render with an orthographic projection; the extra passes are kept out of that fragile context */
	static boolean inGui() {
		return RenderSystem.getVertexSorting() == VertexSorting.ORTHOGRAPHIC_Z;
	}

	static int withAlpha(int argb, float factor) {
		return factor >= 1f ? argb : Math.round((argb >>> 24) * Math.max(0f, factor)) << 24 | (argb & 0xFFFFFF);
	}

	/**
	 * Draws the model once more with the render type. Some renderers request other buffers while drawing (bones with their own texture), which makes the buffer source close the
	 * one in use ("Not building!"): inside this pass every request is answered with the one buffer of the render type
	 */
	static <K, T> void drawPass(AzRendererPipelineContext<K, T> context, RenderType type, int argb) {
		final RenderType prevType = context.renderType();
		final var prevBuffer = context.vertexConsumer();
		final MultiBufferSource prevSource = context.multiBufferSource();
		final int prevColor = context.renderColor();
		final MultiBufferSource single = t -> prevSource.getBuffer(type);

		try {
			context.setMultiBufferSource(single);
			context.setRenderType(type);
			context.setVertexConsumer(single.getBuffer(type));
			context.setRenderColor(argb);
			context.rendererPipeline().reRender(context);
		}
		finally {
			context.setMultiBufferSource(prevSource);
			context.setRenderType(prevType);
			context.setVertexConsumer(prevBuffer);
			context.setRenderColor(prevColor);
		}
	}
}
