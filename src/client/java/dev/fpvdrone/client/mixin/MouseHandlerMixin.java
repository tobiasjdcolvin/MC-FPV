package dev.fpvdrone.client.mixin;

import dev.fpvdrone.client.DronePilot;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the player's body facing the same way while they are flying. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void fpvdrone$noTurning(CallbackInfo info) {
		if (DronePilot.flying() != null) {
			info.cancel();
		}
	}
}
