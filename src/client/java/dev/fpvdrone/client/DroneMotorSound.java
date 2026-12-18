package dev.fpvdrone.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.fpvdrone.ModSounds;
import dev.fpvdrone.client.StickMapping.Sticks;
import dev.fpvdrone.entity.DroneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * The buzz of one of a flying drone's four motors. Each motor gets its own speed, mixed from the sticks the way
 * a flight controller does it (rolling right speeds up the left motors, and so on), plus a slow drift of its
 * own, so the four never sound quite in step.
 */
public class DroneMotorSound extends AbstractTickableSoundInstance {
	private static final Map<Integer, List<DroneMotorSound>> PLAYING = new HashMap<>();
	/** Which side each motor is on: right (+1) or left (-1), and front (+1) or back (-1). */
	private static final int[][] MOTORS = {{-1, 1}, {1, 1}, {-1, -1}, {1, -1}};
	/** How much a full stick deflection changes a motor's speed. */
	private static final float MIX = 0.22f;

	private final DroneEntity drone;
	private final boolean own;
	private final int right;
	private final int front;
	/** Diagonal motors spin the same way; yaw speeds up one diagonal pair. */
	private final int spin;
	private final float driftSpeed;
	private final float driftPhase;
	private float power;
	private int age;

	private DroneMotorSound(DroneEntity drone, boolean own, int motor) {
		super(ModSounds.DRONE_MOTOR, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
		this.drone = drone;
		this.own = own;
		right = MOTORS[motor][0];
		front = MOTORS[motor][1];
		spin = right * front;
		driftSpeed = 0.07f + 0.05f * random.nextFloat();
		driftPhase = random.nextFloat() * Mth.TWO_PI;
		looping = true;
		delay = 0;
		// Your own drone is where you hear from, so its sound stays at your ears instead of trailing a tick behind.
		relative = own;
		follow();
	}

	/** Starts the motor sounds of every drone in flight that has none yet. */
	public static void startForFlyingDrones(Minecraft minecraft) {
		PLAYING.values().removeIf(motors -> motors.stream().allMatch(AbstractTickableSoundInstance::isStopped));
		if (minecraft.level == null || minecraft.player == null) {
			return;
		}
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity instanceof DroneEntity drone && drone.hasPilot() && !PLAYING.containsKey(drone.getId())) {
				boolean own = drone.isPilot(minecraft.player);
				List<DroneMotorSound> motors = new ArrayList<>();
				for (int i = 0; i < MOTORS.length; i++) {
					DroneMotorSound sound = new DroneMotorSound(drone, own, i);
					motors.add(sound);
					minecraft.getSoundManager().play(sound);
				}
				PLAYING.put(drone.getId(), motors);
			}
		}
	}

	@Override
	public void tick() {
		if (drone.isRemoved() || !drone.hasPilot()) {
			stop();
			return;
		}
		age++;
		follow();
	}

	private void follow() {
		if (own) {
			x = 0;
			y = 0;
			z = 0;
		} else {
			x = drone.getX();
			y = drone.getY();
			z = drone.getZ();
		}
		DronePilot pilot = DronePilot.flying();
		float target;
		if (own && pilot != null) {
			Sticks sticks = pilot.sticks();
			target = sticks.throttle()
					+ MIX * (-right * sticks.roll() - front * sticks.pitch() + spin * sticks.yaw());
		} else {
			// Someone else's drone: guess the throttle from how fast it moves.
			target = 0.35f + (float) Math.min(0.65, drone.getDeltaMovement().length() * 20 / 30);
		}
		target += 0.025f * Mth.sin(age * driftSpeed + driftPhase);
		target = Math.clamp(target, 0, 1);
		// Motors spin up and down quickly, but not instantly; small steps also keep the pitch from crackling.
		power += (target - power) * 0.3f;
		pitch = Mth.lerp(power, 0.6f, 1.85f);
		volume = Mth.lerp(power, 0.1f, 0.19f);
	}

	/** For the test: the pitch of the first motor of the given drone, or -1 if it has no sound. */
	public static float pitchOf(DroneEntity drone) {
		List<DroneMotorSound> motors = PLAYING.get(drone.getId());
		return motors == null ? -1 : motors.getFirst().getPitch();
	}

	/** For the test: whether any motor sound is still going. */
	public static boolean anyPlaying() {
		return PLAYING.values().stream().flatMap(List::stream).anyMatch(sound -> !sound.isStopped());
	}
}
