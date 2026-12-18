package dev.fpvdrone;

import dev.fpvdrone.entity.ModEntities;
import dev.fpvdrone.item.ModItems;
import dev.fpvdrone.network.DronePayloads;
import dev.fpvdrone.network.DroneServer;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FpvDrone implements ModInitializer {
	public static final String MOD_ID = "fpvdrone";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModSounds.init();
		ModItems.init();
		ModEntities.init();
		DronePayloads.register();
		DroneServer.init();
		LOGGER.info("FPV Drone loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
