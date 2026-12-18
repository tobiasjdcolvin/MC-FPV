package dev.fpvdrone.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.fpvdrone.FpvDrone;
import dev.fpvdrone.entity.ModEntities;
import dev.fpvdrone.entity.DroneEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

/** Client-only setup: controller, flying, display and drawing. */
public class FpvDroneClient implements ClientModInitializer {
	private final ControllerInput controller = new ControllerInput();
	private final ControllerConfig config =
			new ControllerConfig(FabricLoader.getInstance().getConfigDir().resolve("fpvdrone-controller.json"));

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(FpvDrone.id("drone"));
		KeyMapping calibrateKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.fpvdrone.calibrate", InputConstants.KEY_J, category));
		KeyMapping endlessKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.fpvdrone.endless_laps", InputConstants.KEY_N, category));

		DronePilot pilot = new DronePilot(controller, config, calibrateKey);
		DroneEntity.setClientHooks(pilot::launch, pilot::hint);
		EntityRendererRegistry.register(ModEntities.DRONE, DroneRenderer::new);
		EntityRendererRegistry.register(ModEntities.HOOP, HoopRenderer::new);

		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			controller.poll();
			Course.refresh(minecraft);
			pilot.tick();
			DroneMotorSound.startForFlyingDrones(minecraft);
			while (endlessKey.consumeClick()) {
				pilot.toggleEndless(endlessKey);
			}
			while (calibrateKey.consumeClick()) {
				if (minecraft.gui.screen() == null && !pilot.isFlying()) {
					minecraft.gui.setScreen(new CalibrationScreen(controller, config));
				}
			}
		});
		HudElementRegistry.addLast(FpvDrone.id("flight"), new FlightHud(pilot));
	}
}
