package com.assetsadditions.mixin.geckolib;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two fixes for GeckoLib's animated-texture frame interpolation:
 * <ul>
 * <li>skips the interpolation while the glow mask is still loading asynchronously (its buffer can be {@code null}), which would crash the render thread</li>
 * <li>GeckoLib blends only the colors and keeps the alpha of the previous frame, so the alpha jumps once per frame. Emissive ({@code _e}) textures carry
 * their brightness in the alpha, which made glowing animations look abrupt: the alpha is blended too (for animations with equal frame times)</li>
 * </ul>
 */
@Mixin(targets = "software.bernie.geckolib.cache.texture.AnimatableTexture$AnimationContents$Texture", remap = false)
public abstract class AnimatedGlowSafetyMixin {
	@Shadow @Final protected int framePanelSize;
	@Shadow @Final protected int totalFrameTime;
	@Shadow protected int currentFrame;
	@Shadow protected int currentSubframe;

	@Inject(method = "generateInterpolatedFrame", at = @At("HEAD"), cancellable = true, require = 0)
	private void packfx$skipUnready(int textureId, NativeImage image, NativeImage interpolatedFrame, CallbackInfo ci) {
		if (image == null || interpolatedFrame == null)
			ci.cancel();
	}

	@Inject(method = "generateInterpolatedFrame", at = @At("TAIL"), require = 0)
	private void packfx$blendAlpha(int textureId, NativeImage image, NativeImage interpolatedFrame, CallbackInfo ci) {
		try {
			if (image == null || interpolatedFrame == null || this.framePanelSize <= 0)
				return;

			final int width = interpolatedFrame.getWidth();
			final int height = interpolatedFrame.getHeight();
			final int frameCount = this.framePanelSize * (image.getHeight() / height);

			if (frameCount < 2 || this.totalFrameTime % frameCount != 0)
				return;

			final int frameTime = this.totalFrameTime / frameCount;
			final int next = (this.currentFrame + 1) % frameCount;

			if (next == this.currentFrame)
				return;

			final double progress = 1 - (double)this.currentSubframe / frameTime;
			final int prevX = this.currentFrame % this.framePanelSize * width;
			final int prevY = this.currentFrame / this.framePanelSize * height;
			final int nextX = next % this.framePanelSize * width;
			final int nextY = next / this.framePanelSize * height;
			boolean changed = false;

			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					final int prevAlpha = image.getPixelRGBA(x + prevX, y + prevY) >>> 24;
					final int nextAlpha = image.getPixelRGBA(x + nextX, y + nextY) >>> 24;

					if (prevAlpha == nextAlpha)
						continue;

					final int alpha = (int)(progress * prevAlpha + (1 - progress) * nextAlpha) & 255;

					interpolatedFrame.setPixelRGBA(x, y, interpolatedFrame.getPixelRGBA(x, y) & 0x00FFFFFF | alpha << 24);
					changed = true;
				}
			}

			if (changed) {
				TextureUtil.prepareImage(textureId, 0, width, height);
				interpolatedFrame.upload(0, 0, 0, 0, 0, width, height, false, false);
			}
		}
		catch (RuntimeException ignored) {
			// purely cosmetic, never let it break rendering
		}
	}
}
