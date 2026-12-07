package com.assetsadditions.azurelib.layer;

import com.assetsadditions.core.IrisCompat;
import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureInspector;
import com.assetsadditions.core.render.ArmorGlowType;

import mod.azure.azurelib.common.cache.texture.AzAbstractTexture;
import mod.azure.azurelib.common.cache.texture.AzGlowCoverage;
import mod.azure.azurelib.common.render.AzQuadFilter;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.AzArmorRendererPipeline;
import mod.azure.azurelib.common.render.layer.AzAutoGlowingLayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The {@code _e} glow for AzureLib renderers. It is an {@link AzAutoGlowingLayer} (which AzureLib itself uses for {@code _glowmask}) that is attached automatically
 * to every renderer that has none, and that draws nothing unless the current texture has an emissive companion in the loaded resource packs
 * <p>
 * The texture lookup is redirected to the {@code _e} file by {@code AzAbstractTextureMixin}; this layer adds the settings: glow strength, fading with the distance,
 * the pulse of the mcmeta file, the depth offset of armor
 */
public class PackEmissiveAzLayer<K, T> extends AzAutoGlowingLayer<K, T> {
	private static final Map<String, Long> LOGGED = new ConcurrentHashMap<>();

	/** The share of the glow that is drawn by the current pass, read by {@link #getGlowColor} (rendering is single threaded) */
	private float part = 1f;

	/** True for the glow of the {@code _iet} texture, which a rule (nearGlow...) changes; false for the plain {@code _e} glow */
	private final boolean dynamic;

	public PackEmissiveAzLayer() {
		this(false);
	}

	public PackEmissiveAzLayer(boolean dynamic) {
		this.dynamic = dynamic;
	}

	@Override
	public void render(AzRendererPipelineContext<K, T> context) {
		if (!this.dynamic) {
			renderGlow(context);
			return;
		}

		// everything AzureLib looks up while this is set (the glow texture, its render type) is taken from the _iet file
		PackFx.GLOW_SUFFIX.set(PackFx.DYNAMIC_EMISSIVE_SUFFIX);

		try {
			renderGlow(context);
		}
		finally {
			PackFx.GLOW_SUFFIX.remove();
		}
	}

	private void renderGlow(AzRendererPipelineContext<K, T> context) {
		final ResourceLocation texture = context.rendererPipeline().config().textureLocation(context.currentEntity(), context.animatable());

		if (texture == null)
			return;

		final boolean has = this.dynamic ? TextureInspector.hasDynamicCompanion(texture) : TextureInspector.hasEmissiveCompanion(texture);

		if (PackFxConfig.verbose() && (has || !this.dynamic))
			log(context, texture, has);

		if (!PackFxConfig.emissive() || !has || (this.dynamic && AzRules.skipDynamic(context)))
			return;

		final Entity entity = context.currentEntity() != null ? context.currentEntity() : context.animatable() instanceof Entity e ? e : null;
		final float fade = entity != null ? PackFxConfig.fade(entity) : 1f;
		float strength = PackFxConfig.emissiveStrength() * fade;
		final TextureInspector.Pulse pulse = TextureInspector.pulse(texture);

		if (pulse != null) {
			final net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;

			strength *= pulse.factor((level == null ? 0L : level.getGameTime()) + context.partialTick());
		}

		// With an _iet texture the rule belongs to it, and the _e texture always shines; without one the legacy nearGlow rule changes the _e glow as before
		final com.assetsadditions.core.NearGlow.Rule near = this.dynamic ? TextureInspector.rule(texture, "iet") : TextureInspector.hasDynamicCompanion(texture) ? null : TextureInspector.nearGlow(texture);

		if (near != null)
			strength *= AzRules.factor(near, context);

		// With an Iris shader pack the glow pass is not seen in the first person hand: the glow is drawn after the item with a render type Iris sorts last (see HandGlowType)
		if (context instanceof mod.azure.azurelib.common.render.item.AzItemRendererPipelineContext && com.assetsadditions.core.render.HandContext.firstPerson() && IrisCompat.shadersOn()) {
			final RenderType handType = com.assetsadditions.core.render.HandGlowType.of(AzAbstractTexture.getEmissiveResource(texture));
			final int tint = Math.round(Math.min(1f, strength) * 255f);

			if (PackFxConfig.verbose() && System.currentTimeMillis() - LOGGED.getOrDefault(texture + "#hand", 0L) > 1000L) {
				LOGGED.put(texture + "#hand", System.currentTimeMillis());
				PackFx.LOGGER.info("  glow of {} in the first person hand with Iris shaders (AzureLib): drawn as {}, strength {}", texture, handType, strength);
			}

			AzRules.drawPass(context, handType, 0xFF000000 | tint << 16 | tint << 8 | tint);

			return;
		}

		// Above 100% the glow pass is repeated (the last pass with the remaining fraction), which only adds up over partly transparent pixels
		for (float left = strength; left >= 0.01f; left -= 1f) {
			this.part = Math.min(1f, left);

			super.render(context);
		}

		this.part = 1f;
	}

	/** A weaker glow is blended into the base texture (which stays under the glowing pixels, see the keepBase option); without that the colour is dimmed instead */
	@Override
	protected int getGlowColor(AzRendererPipelineContext<K, T> context) {
		if (this.part >= 1f)
			return super.getGlowColor(context);

		final int tint = this.part < 0f ? 0 : Math.round(this.part * 255f);

		return PackFxConfig.on(PackFxConfig.KEEP_BASE) ? tint << 24 | 0xFFFFFF : 0xFF000000 | tint << 16 | tint << 8 | tint;
	}

	/** Armor: the glow gets the depth offset of the armor render type, see ArmorGlowType */
	@Override
	protected RenderType determineRenderType(AzRendererPipelineContext<K, T> context) {
		final RenderType type = super.determineRenderType(context);

		if (type == null || !(context.rendererPipeline() instanceof AzArmorRendererPipeline))
			return type;

		final ResourceLocation texture = context.rendererPipeline().config().textureLocation(context.currentEntity(), context.animatable());

		return texture != null && type == AzAbstractTexture.getRenderType(texture) ? ArmorGlowType.of(AzAbstractTexture.getEmissiveResource(texture)) : type;
	}

	/** Overriding the render type switches the quad culling of the base class off; this gives it back (only the quads that hold glow pixels are drawn) */
	@Override
	protected @Nullable AzQuadFilter glowFilter(AzRendererPipelineContext<K, T> context) {
		final ResourceLocation texture = context.rendererPipeline().config().textureLocation(context.currentEntity(), context.animatable());

		return texture == null ? null : AzGlowCoverage.get(AzAbstractTexture.getEmissiveResource(texture));
	}

	private void log(AzRendererPipelineContext<?, ?> context, ResourceLocation texture, boolean has) {
		final String id = texture + (this.dynamic ? "#iet" : "#e");
		final long now = System.currentTimeMillis();

		if (now - LOGGED.getOrDefault(id, 0L) < 1000L)
			return;

		LOGGED.put(id, now);
		PackFx.LOGGER.info("Glow layer ({}, AzureLib) of {} on {}: companion file {}, glow setting {}, Iris shaders: {}", this.dynamic ? "_iet" : "_e", texture, context.rendererPipeline().getClass().getSimpleName(), has ? "found" : "NOT found", PackFxConfig.emissive(), IrisCompat.shadersOn());

		if (has) {
			try {
				// the lookup of the glow texture follows the suffix set for this layer
				final ResourceLocation glow = AzAbstractTexture.getEmissiveResource(texture);
				final var made = Minecraft.getInstance().getTextureManager().getTexture(glow, net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getTexture());

				PackFx.LOGGER.info("  glow texture {}: {} ({})", glow, made.getClass().getSimpleName(), made == net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getTexture() ? "NOT generated yet" : "generated");
			}
			catch (RuntimeException ex) {
				PackFx.LOGGER.warn("  unable to inspect the glow texture ({})", ex.toString());
			}
		}
	}
}
