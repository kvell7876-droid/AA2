package com.assetsadditions.geckolib.layer;

import com.assetsadditions.core.render.ArmorGlowType;
import com.assetsadditions.core.render.HandGlowType;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureInspector;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * An {@link AutoGlowingGeoLayer} that is attached automatically to every GeckoLib renderer that doesn't already have one.
 * <p>
 * It renders nothing unless the current texture actually has an emissive companion in the loaded resource packs
 * ({@code foo_e.png}, or GeckoLib's own {@code foo_glowmask.png}), so models without one are unaffected
 */
public class PackEmissiveGeoLayer<T extends GeoAnimatable> extends AutoGlowingGeoLayer<T> {
	private static long lastLog;
	private static final java.util.Map<String, Long> LOGGED = new java.util.concurrent.ConcurrentHashMap<>();
	public static net.minecraft.world.item.ItemDisplayContext context;

	/** True for the glow of the {@code _iet} texture, which a rule (nearGlow...) changes; false for the plain {@code _e} glow */
	private final boolean dynamic;

	public PackEmissiveGeoLayer(GeoRenderer<T> renderer) {
		this(renderer, false);
	}

	public PackEmissiveGeoLayer(GeoRenderer<T> renderer, boolean dynamic) {
		super(renderer);

		this.dynamic = dynamic;
	}

	@Override
	public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		if (!this.dynamic) {
			renderGlow(poseStack, animatable, bakedModel, renderType, bufferSource, buffer, partialTick, packedLight, packedOverlay);
			return;
		}

		// everything GeckoLib looks up while this is set (the glow texture, its render type) is taken from the _iet file
		PackFx.GLOW_SUFFIX.set(PackFx.DYNAMIC_EMISSIVE_SUFFIX);

		try {
			renderGlow(poseStack, animatable, bakedModel, renderType, bufferSource, buffer, partialTick, packedLight, packedOverlay);
		}
		finally {
			PackFx.GLOW_SUFFIX.remove();
		}
	}

	/** Armor: the glow gets the depth offset of the armor render type, see ArmorGlowType */
	@Override
	protected RenderType getRenderType(T animatable, @Nullable MultiBufferSource bufferSource) {
		final RenderType type = super.getRenderType(animatable, bufferSource);

		if (type == null || !(getRenderer() instanceof software.bernie.geckolib.renderer.GeoArmorRenderer<?>))
			return type;

		final net.minecraft.resources.ResourceLocation texture = getTextureResource(animatable);

		return type == software.bernie.geckolib.cache.texture.AutoGlowingTexture.getRenderType(texture) ? ArmorGlowType.of(software.bernie.geckolib.cache.texture.AutoGlowingTexture.getEmissiveResource(texture)) : type;
	}

	private void renderGlow(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		final net.minecraft.resources.ResourceLocation texture = getTextureResource(animatable);

		final boolean has = this.dynamic ? TextureInspector.hasDynamicCompanion(texture) : TextureInspector.hasEmissiveCompanion(texture);

		if (PackFxConfig.verbose()) {
			// once a second per texture and kind: what this layer sees (renders of items, armor, mobs and blocks alike)
			final String id = texture + (this.dynamic ? "#iet" : "#e");
			final long now = System.currentTimeMillis();

			if (now - LOGGED.getOrDefault(id, 0L) > 1000L && (has || !this.dynamic)) {
				LOGGED.put(id, now);
				com.assetsadditions.core.PackFx.LOGGER.info("Glow layer ({}) of {} on {}: companion file {}, glow setting {}, drawn as {}, Iris shaders: {}", this.dynamic ? "_iet" : "_e", texture, getRenderer().getClass().getSimpleName(), has ? "found" : "NOT found", PackFxConfig.emissive(), context, com.assetsadditions.core.IrisCompat.shadersOn());

				if (has) {
					// what GeckoLib made of the companion file: the generated glow texture must be an AutoGlowingTexture of the size of the base texture
					try {
						final net.minecraft.resources.ResourceLocation glow = software.bernie.geckolib.cache.texture.AutoGlowingTexture.getEmissiveResource(texture);
						final net.minecraft.client.renderer.texture.AbstractTexture made = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(glow, net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getTexture());
						final net.minecraft.client.renderer.texture.AbstractTexture missing = net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getTexture();

						com.assetsadditions.core.PackFx.LOGGER.info("  glow texture {}: {} ({}), render type of the glow: {}", glow, made.getClass().getSimpleName(), made == missing ? "NOT generated yet" : "generated", getRenderType(animatable, bufferSource));
					}
					catch (RuntimeException ex) {
						com.assetsadditions.core.PackFx.LOGGER.warn("  unable to inspect the glow texture ({})", ex.toString());
					}
				}
			}
		}

		if (!PackFxConfig.emissive() || !has || (this.dynamic && RuleHolder.skipDynamic(animatable, getRenderer())))
			return;

		final float fade = animatable instanceof net.minecraft.world.entity.Entity entity ? PackFxConfig.fade(entity) : 1f;
		final TextureInspector.Pulse pulse = TextureInspector.pulse(texture);
		float strength = PackFxConfig.emissiveStrength() * fade;

		if (pulse != null) {
			final net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;

			strength *= pulse.factor((level == null ? 0L : level.getGameTime()) + partialTick);
		}

		// too far away or switched off: no need to search for anything
		if (strength < 0.01f)
			return;

		// With an _iet texture the rule belongs to it, and the _e texture always shines; without one the legacy nearGlow rule changes the _e glow as before
		final com.assetsadditions.core.NearGlow.Rule near = this.dynamic ? TextureInspector.rule(texture, "iet") : TextureInspector.hasDynamicCompanion(texture) ? null : TextureInspector.nearGlow(texture);

		if (near != null)
			strength *= RuleHolder.factor(near, animatable, getRenderer());

		if (PackFxConfig.verbose() && System.currentTimeMillis() - LOGGED.getOrDefault(texture + "#path" + this.dynamic, 0L) > 1000L) {
			LOGGED.put(texture + "#path" + this.dynamic, System.currentTimeMillis());
			com.assetsadditions.core.PackFx.LOGGER.info("  glow strength {} (setting {}, rule {}), pulse {}", strength, PackFxConfig.emissiveStrength(), near != null, pulse != null);
		}

		if (strength < 0.01f)
			return;

		// With an Iris shader pack the glow pass of GeckoLib is not seen in the first person hand (and a plain cutout pass there is covered by the item's own translucent
		// pass, as with the Enchanter's Sword). HandGlowType is a render type Iris draws after the item in the same pass
		if (getRenderer() instanceof software.bernie.geckolib.renderer.GeoItemRenderer<?> && context != null && context.firstPerson() && com.assetsadditions.core.IrisCompat.shadersOn()) {
			final RenderType handType = HandGlowType.of(software.bernie.geckolib.cache.texture.AutoGlowingTexture.getEmissiveResource(texture));

			// A weaker glow is not dimmed (an opaque pass would then replace the item with dark colours) but lit less: the light goes from the usual light of the item
			// (the glow then looks like the item itself) to the full brightness. No enlarging here (see HandGlowType); the colours stay as they are
			final float part = Math.min(1f, strength);
			final int block = Math.round(net.minecraft.client.renderer.LightTexture.block(packedLight) + (15 - net.minecraft.client.renderer.LightTexture.block(packedLight)) * part);
			final int sky = Math.round(net.minecraft.client.renderer.LightTexture.sky(packedLight) + (15 - net.minecraft.client.renderer.LightTexture.sky(packedLight)) * part);

			getRenderer().reRender(bakedModel, poseStack, bufferSource, animatable, handType, bufferSource.getBuffer(handType), partialTick, net.minecraft.client.renderer.LightTexture.pack(block, sky),
					packedOverlay, getRenderer().getRenderColor(animatable, partialTick, packedLight).argbInt());

			return;
		}

		if (strength == 1f && fade == 1f && pulse == null && near == null) {
			super.render(poseStack, animatable, bakedModel, renderType, bufferSource, buffer, partialTick, packedLight, packedOverlay);
			return;
		}

		final RenderType glowType = getRenderType(animatable, bufferSource);

		if (glowType == null)
			return;

		final int base = getRenderer().getRenderColor(animatable, partialTick, packedLight).argbInt();

		// A weaker glow is blended into the base texture (which stays under the glowing pixels, see the keepBase option); without that the colour is dimmed instead.
		// Above 100% the glow pass is repeated (the last pass with the remaining fraction), which only adds up over partly transparent pixels
		for (float left = strength; left > 0f; left -= 1f) {
			final float part = Math.min(1f, left);

			getRenderer().reRender(bakedModel, poseStack, bufferSource, animatable, glowType, bufferSource.getBuffer(glowType), partialTick, net.minecraft.client.renderer.LightTexture.FULL_SKY, packedOverlay, scale(base, part));
		}
	}

	private static int scale(int argb, float part) {
		if (PackFxConfig.on(PackFxConfig.KEEP_BASE))
			return Math.round((argb >>> 24) * part) << 24 | (argb & 0xFFFFFF);

		return (argb & 0xFF000000) | Math.round((argb >> 16 & 255) * part) << 16 | Math.round((argb >> 8 & 255) * part) << 8 | Math.round((argb & 255) * part);
	}
}
