package dev.fpvdrone.client.mixin;

import dev.fpvdrone.client.DronePilot;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the camera on the drone. Minecraft's own camera cannot lean sideways, so its rotation is replaced. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private Quaternionf rotation;
	@Shadow
	@Final
	private Vector3f forwards;
	@Shadow
	@Final
	private Vector3f up;
	@Shadow
	@Final
	private Vector3f left;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "update", at = @At("HEAD"))
	private void fpvdrone$fly(DeltaTracker deltaTracker, CallbackInfo info) {
		DronePilot pilot = DronePilot.flying();
		if (pilot != null) {
			pilot.frame();
		}
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void fpvdrone$lookThroughDrone(float partialTick, CallbackInfo info) {
		DronePilot pilot = DronePilot.flying();
		if (pilot == null || !minecraft.options.getCameraType().isFirstPerson()) {
			return;
		}

		Quaternionf view = pilot.cameraRotation();
		Vector3f forward = view.transform(new Vector3f(0, 0, -1));
		float yRot = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
		float xRot = (float) -Math.toDegrees(Math.asin(Math.clamp(forward.y, -1f, 1f)));
		// Also marks the camera's matrices as changed.
		setRotation(yRot, xRot);
		rotation.set(view);
		forwards.set(forward);
		view.transform(up.set(0, 1, 0));
		view.transform(left.set(-1, 0, 0));
		setPosition(pilot.cameraPosition());
	}
}
