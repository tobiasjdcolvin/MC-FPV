package dev.fpvdrone.client.mixin;

import dev.fpvdrone.client.DronePilot;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the player's hands in the drone's view. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandsMixin {
	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void fpvdrone$hideHands(CallbackInfo info) {
		if (DronePilot.flying() != null) {
			info.cancel();
		}
	}
}
