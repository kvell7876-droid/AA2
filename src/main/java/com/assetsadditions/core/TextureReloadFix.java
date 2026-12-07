package com.assetsadditions.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * After a resource reload, a texture of a model engine that used to have no animation is still a plain {@link SimpleTexture}, even if the reloaded resource now has one.
 * The first time each texture is used after a reload it is checked, and a plain texture whose resource has an animation is released, so that the engine creates
 * its animated texture again the next time it asks for it
 */
public final class TextureReloadFix {
	/** What the engine's texture classes are, the only thing that differs between the engines */
	public interface Kinds {
		/** The engine's animatable texture (made for textures that may have an animation) */
		boolean isAnimatable(AbstractTexture texture);

		/** An animatable texture that holds an animation now */
		boolean isAnimated(AbstractTexture texture);

		/** A glow texture the engine made from a base texture */
		boolean isGlow(AbstractTexture texture);
	}

	private final Kinds kinds;
	private final Set<ResourceLocation> checked = ConcurrentHashMap.newKeySet();
	private final Set<ResourceLocation> known = ConcurrentHashMap.newKeySet();
	private volatile boolean pending;
	private volatile boolean pendingTick;
	private int wait;
	/** Ticks since the textures were rebuilt, while the glow textures still have to be made again after them (-1: nothing to do) */
	private int glowWait = -1;

	public TextureReloadFix(Kinds kinds) {
		this.kinds = kinds;
	}

	/** Called on every resource reload, so that every texture is checked once again */
	public void reset() {
		checked.clear();
		pending = true;
		pendingTick = true;
		wait = 0;
	}

	/** Releases the texture, and the glowing textures the engine made from it, so that they are made again from the current resources the next time they are asked for */
	private void recreate(TextureManager textures, ResourceLocation path, String reason) {
		PackFx.LOGGER.info("Recreating texture {} after the resources changed: {}", path, reason);

		// the glow goes first and the base after it; the glow is made once more a few ticks later (see tick), when the base is loaded with its new animation
		final int released = releaseGlow(textures, path);

		textures.release(path);

		if (PackFxConfig.verbose())
			PackFx.LOGGER.info("  released {} and {} glow texture(s) of it", path, released);
	}

	/**
	 * Releases the glowing textures the engine made from the texture. the engine builds a glow texture from the base texture and, for an animated one, hands the glow
	 * frames over to the base's animation. When a resource reload reloads the glow texture before the base texture, the hand-over goes to the old animation:
	 * the new base is then left with the glowing pixels in it and a glow that doesn't animate. Making the glow again after the reload fixes both
	 */
	private int releaseGlow(TextureManager textures, ResourceLocation path) {
		int released = 0;
		final String file = path.getPath();
		final int dot = file.lastIndexOf('.');
		final String stem = dot < 0 ? file : file.substring(0, dot);
		final String extension = dot < 0 ? "" : file.substring(dot);

		for (String suffix : new String[] {PackFx.EMISSIVE_SUFFIX, PackFx.DYNAMIC_EMISSIVE_SUFFIX, "_glowmask"}) {
			final ResourceLocation glow = path.withPath(stem + suffix + extension);

			final AbstractTexture found = textures.getTexture(glow, MissingTextureAtlasSprite.getTexture());

			if (found == MissingTextureAtlasSprite.getTexture())
				continue;

			if (PackFxConfig.verbose())
				PackFx.LOGGER.info("  glow texture {} is a {} (known glow kind: {})", glow, found.getClass().getName(), this.kinds.isGlow(found));

			if (this.kinds.isGlow(found)) {
				textures.release(glow);
				released++;
			}
		}

		return released;
	}

	/** The glow textures of every animated texture seen, made again once more: by now the base textures have been loaded with their new animation, which the glow frames are handed over to */
	private void releaseAnimatedGlow(Minecraft mc) {
		final TextureManager textures = mc.getTextureManager();
		int count = 0;

		for (ResourceLocation known : known) {
			if (textures.getTexture(known, MissingTextureAtlasSprite.getTexture()) instanceof AbstractTexture t0 && this.kinds.isAnimated(t0)) {
				count += releaseGlow(textures, known);
			}
		}

		if (PackFxConfig.verbose())
			PackFx.LOGGER.info("Made {} glow texture(s) of animated textures again, after their base textures were loaded ({} texture(s) known)", count, known.size());
	}

	/** The command: makes every the engine texture seen so far (and its glow textures) again from the current resources. Returns how many */
	public int recreateAll() {
		final TextureManager textures = Minecraft.getInstance().getTextureManager();
		int count = 0;

		for (ResourceLocation path : known) {
			recreate(textures, path, "the reload command");
			count++;
		}

		glowWait = 0;

		if (PackFxConfig.verbose())
			PackFx.LOGGER.info("The textures command: {} texture(s) made again, their glow textures follow in a few ticks", count);

		return count;
	}

	/**
	 * What the /assetsadditions textures command does, done by itself after every resource reload: a few ticks after the loading screen is gone, and once more a few
	 * seconds later (the first pass can come while the engine is still making the glow textures of the old state; the command, which works, is only ever used later).
	 * Only the engine textures whose resource has an animation (or that are animated now) are touched, so it costs nothing while playing
	 */
	public void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
		final Minecraft mc = Minecraft.getInstance();

		if (glowWait >= 0 && mc.getOverlay() == null && mc.player != null && PackFxConfig.animatedFix() && ++glowWait >= 15) {
			glowWait = -1;
			releaseAnimatedGlow(mc);
		}

		if (!pendingTick || mc.getOverlay() != null || mc.player == null || !PackFxConfig.animatedFix())
			return;

		wait++;

		if (wait != 10 && wait != 80)
			return;

		final boolean last = wait == 80;
		int count = 0;

		if (last) {
			pendingTick = false;
			wait = 0;
		}

		final TextureManager textures = mc.getTextureManager();

		for (ResourceLocation known : known) {
			if (textures.getTexture(known, MissingTextureAtlasSprite.getTexture()) instanceof AbstractTexture t0 && this.kinds.isAnimatable(t0) || hasAnimation(mc, known)) {
				recreate(textures, known, "an animated texture is rebuilt after the resources changed (" + (last ? "second" : "first") + " pass)");
				count++;
			}
		}

		glowWait = 0;

		if (PackFxConfig.verbose())
			PackFx.LOGGER.info("Rebuilt {} animated texture(s) after the resources changed ({} pass)", count, last ? "second" : "first");
	}

	private static boolean hasAnimation(Minecraft mc, ResourceLocation path) {
		try {
			final Optional<Resource> resource = mc.getResourceManager().getResource(path);

			return resource.isPresent() && resource.get().metadata().getSection(AnimationMetadataSection.SERIALIZER).isPresent();
		}
		catch (IOException | RuntimeException ex) {
			return false;
		}
	}

	public void check(ResourceLocation path) {
		final Minecraft mc = Minecraft.getInstance();

		known.add(path);

		// The game keeps drawing the world while the resources are reloaded behind the loading screen. A texture checked then would be marked as done while it is
		// still being reloaded (or is about to be), and never looked at again; so nothing is checked until the loading screen is gone
		if (mc.getOverlay() != null)
			return;

		// Once per reload, as soon as the loading screen is gone: every texture seen before is looked at, not only the one being drawn right now
		if (pending) {
			pending = false;

			for (ResourceLocation known : known)
				examine(mc, known);
		}

		if (checked.add(path))
			examine(mc, path);
	}

	private void examine(Minecraft mc, ResourceLocation path) {
		checked.add(path);

		try {
			final TextureManager textures = mc.getTextureManager();
			final AbstractTexture texture = textures.getTexture(path, MissingTextureAtlasSprite.getTexture());

			if (PackFxConfig.verbose() && (this.kinds.isAnimatable(texture) || texture.getClass() == SimpleTexture.class))
				PackFx.LOGGER.info("Texture {} after reload: {}, animated={}", path, texture.getClass().getSimpleName(), this.kinds.isAnimated(texture));

			// the engine's AnimatableTexture does nothing when it is reloaded from a resource that has no animation (it is only meant to be used for animated ones),
			// so it would keep showing the last frame of the previous, animated, resource. It has to be created again as the plain texture it now is
			if (this.kinds.isAnimatable(texture) && !this.kinds.isAnimated(texture)) {
				recreate(textures, path, "it has no animation anymore");

				return;
			}

			// An animated texture is made again from scratch together with its glow textures (the engine makes both again by itself the next time it needs them): after
			// switching resource packs on and off the order in which the engine's textures were reloaded left some with the whole sheet of frames as the picture
			if (this.kinds.isAnimatable(texture)) {
				recreate(textures, path, "an animated texture is rebuilt after the resources changed");

				return;
			}

			// Only exactly plain textures: the engine's own, dynamic and other kinds of texture are left alone
			if (texture.getClass() != SimpleTexture.class)
				return;

			final Optional<Resource> resource = mc.getResourceManager().getResource(path);

			if (resource.isPresent() && resource.get().metadata().getSection(AnimationMetadataSection.SERIALIZER).isPresent())
				recreate(textures, path, "it has an animation now");
		}
		catch (IOException | RuntimeException ex) {
			PackFx.LOGGER.debug("Unable to check the animation of {} after a resource reload", path, ex);
		}
	}
}
