package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureReloadFix;
import com.assetsadditions.azurelib.AzureLibEngine;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.packs.resources.ResourceManager;
import mod.azure.azurelib.common.cache.texture.AnimatableTexture;

import java.io.IOException;


/**
 * Fixes animated AzureLib textures breaking when a resource pack that adds or removes their animation is switched on or off without restarting the game.
 * <ul>
 * <li>A texture that was animated and is reloaded without an animation (pack switched off) kept the image and the frames of the old animation.
 * Its animation state is now cleared whenever the texture is (re)loaded, and the new image is loaded like a plain texture</li>
 * <li>A texture that was not animated and is reloaded with an animation (pack switched on) stayed a plain texture and showed the whole frame sheet.
 * See {@link TextureReloadFix}</li>
 * </ul>
 */
@Mixin(value = AnimatableTexture.class, remap = false)
public abstract class AzAnimatableTextureReloadMixin extends SimpleTexture {
	@Shadow protected boolean isAnimated;

	private AzAnimatableTextureReloadMixin(ResourceLocation location) {
		super(location);
	}

	@Inject(method = "load", at = @At("HEAD"), require = 0)
	private void packfx$resetAnimationState(ResourceManager manager, CallbackInfo ci) {
		if (PackFxConfig.animatedFix())
			this.isAnimated = false;
	}

	/**
	 * AzureLib's texture does nothing when the reloaded resource has no (valid) animation, leaving the image of the previous load in the GPU texture:
	 * after switching off a pack that animated the texture, the pack's last frame stayed. Load it like a plain texture then
	 */
	@Inject(method = "load", at = @At("RETURN"), require = 0)
	private void packfx$loadPlainTexture(ResourceManager manager, CallbackInfo ci) throws IOException {
		if (PackFxConfig.animatedFix() && !this.isAnimated)
			super.load(manager);
	}

	@Inject(method = "setAnimationFrame", at = @At("HEAD"), cancellable = true, require = 0)
	private void packfx$skipStaleAnimation(int tick, CallbackInfo ci) {
		if (PackFxConfig.animatedFix() && !this.isAnimated)
			ci.cancel();
	}

	@Inject(method = "setAndUpdate(Lnet/minecraft/resources/ResourceLocation;I)V", at = @At("HEAD"), require = 0)
	private static void packfx$checkAnimationAfterReload(ResourceLocation texturePath, int frameTick, CallbackInfo ci) {
		if (PackFxConfig.animatedFix())
			AzureLibEngine.TEXTURES.check(texturePath);
	}
}
