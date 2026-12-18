package dev.fpvdrone.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.fpvdrone.client.DronePilot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets pilots see their own body from the drone. Normally it is only drawn when the camera belongs to it. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@ModifyExpressionValue(method = "extractVisibleEntities", require = 0,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;entity()Lnet/minecraft/world/entity/Entity;", ordinal = 3))
	private Entity fpvdrone$showPilot(Entity cameraEntity) {
		return DronePilot.flying() != null ? Minecraft.getInstance().player : cameraEntity;
	}
}
