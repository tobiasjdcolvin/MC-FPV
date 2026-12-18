package dev.fpvdrone.network;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import dev.fpvdrone.entity.DroneEntity;
import dev.fpvdrone.item.DroneItem;
import dev.fpvdrone.item.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

/** Keeps track of flying drones on the server. Each player can fly one at a time. */
public final class DroneServer {
	/** Further than any view distance reaches, so only nonsense positions are refused. */
	private static final double FARTHEST = 600;
	/** How close a player must be to a drone to start flying it. */
	private static final double REACH = 8;

	private static final Map<UUID, DroneEntity> DRONES = new HashMap<>();

	private DroneServer() {
	}

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(DronePayloads.Launch.TYPE,
				(payload, context) -> launch(context.player(), payload.drone()));
		ServerPlayNetworking.registerGlobalReceiver(DronePayloads.Move.TYPE,
				(payload, context) -> move(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(DronePayloads.Recall.TYPE,
				(payload, context) -> recall(context.player().getUUID()));
		ServerPlayNetworking.registerGlobalReceiver(DronePayloads.Crash.TYPE,
				(payload, context) -> crash(context.player(), payload));
		ServerTickEvents.END_SERVER_TICK.register(DroneServer::removeAbandoned);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> DRONES.clear());
	}

	private static void launch(ServerPlayer player, int droneId) {
		if (!(player.level().getEntity(droneId) instanceof DroneEntity drone) || drone.hasPilot()
				|| !player.isAlive() || player.isSpectator() || player.distanceToSqr(drone) > REACH * REACH
				|| !DroneItem.wearsGoggles(player) || !player.isHolding(ModItems.CONTROLLER)) {
			return;
		}
		recall(player.getUUID());
		drone.setPilot(player);
		DRONES.put(player.getUUID(), drone);
		player.level().playSound(null, drone.getX(), drone.getY(), drone.getZ(), dev.fpvdrone.ModSounds.DRONE_CONNECT,
				SoundSource.PLAYERS, 0.9f, 1);
	}

	private static void move(ServerPlayer player, DronePayloads.Move move) {
		DroneEntity drone = DRONES.get(player.getUUID());
		if (drone == null || drone.isRemoved() || !isFinite(move.position()) || !isFinite(move.orientation())
				|| move.position().distanceTo(player.position()) > FARTHEST) {
			return;
		}
		drone.setPos(move.position());
		drone.setOrientation(new Quaternionf(move.orientation()).normalize());
	}

	/** Wears the drone down. In creative too, so crashing always counts. A broken drone drops as Broken Drone. */
	private static void crash(ServerPlayer player, DronePayloads.Crash crash) {
		DroneEntity drone = DRONES.get(player.getUUID());
		if (drone == null || drone.isRemoved()) {
			return;
		}
		ItemStack stack = drone.item();
		Vec3 at = drone.position();
		SoundEvent sound = switch (crash.into()) {
			case SOMETHING -> dev.fpvdrone.ModSounds.DRONE_CRASH;
			case WATER -> SoundEvents.GENERIC_SPLASH;
			case LAVA -> SoundEvents.LAVA_EXTINGUISH;
		};
		// The pilot already heard the crash on their own side, the moment it happened.
		player.level().playSound(crash.into() == DronePayloads.Crash.Into.SOMETHING ? player : null, at.x, at.y, at.z, sound,
				SoundSource.PLAYERS, 1, 1);

		int damage = stack.getDamageValue() + Math.clamp(crash.damage(), 0, stack.getMaxDamage());
		if (damage >= stack.getMaxDamage()) {
			ItemStack broken = new ItemStack(ModItems.BROKEN_DRONE);
			broken.copyFrom(DataComponents.CUSTOM_NAME, stack);
			drone.spawnAtLocation(player.level(), broken);
			player.level().playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1, 1);
			DRONES.remove(player.getUUID());
			drone.discard();
		} else {
			stack.setDamageValue(damage);
			drone.setItem(stack);
		}
	}

	private static boolean isFinite(Vec3 vector) {
		return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
	}

	private static boolean isFinite(Quaternionfc rotation) {
		float length = rotation.lengthSquared();
		return Float.isFinite(length) && length > 0.5f && length < 2f;
	}

	/** Ends a flight. The drone stays where it is and drops to the ground. */
	private static void recall(UUID pilot) {
		DroneEntity drone = DRONES.remove(pilot);
		if (drone != null && !drone.isRemoved()) {
			drone.land();
		}
	}

	private static void removeAbandoned(MinecraftServer server) {
		DRONES.entrySet().removeIf(entry -> {
			ServerPlayer pilot = server.getPlayerList().getPlayer(entry.getKey());
			DroneEntity drone = entry.getValue();
			if (pilot != null && pilot.isAlive() && pilot.level() == drone.level() && !drone.isRemoved()) {
				return false;
			}
			if (!drone.isRemoved()) {
				drone.land();
			}
			return true;
		});
	}
}
