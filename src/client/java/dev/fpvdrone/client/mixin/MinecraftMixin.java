package dev.fpvdrone.client.mixin;

import dev.fpvdrone.client.DronePilot;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the player's body from hitting or using things while they are flying. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void fpvdrone$noAttack(CallbackInfoReturnable<Boolean> info) {
		if (DronePilot.flying() != null) {
			info.setReturnValue(false);
		}
	}

	@Inject(method = {"continueAttack", "startUseItem", "pickBlockOrEntity"}, at = @At("HEAD"), cancellable = true)
	private void fpvdrone$noUse(CallbackInfo info) {
		if (DronePilot.flying() != null) {
			info.cancel();
		}
	}
}
