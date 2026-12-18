package dev.fpvdrone.client;

import dev.fpvdrone.client.DroneFlight.Mode;
import dev.fpvdrone.client.StickMapping.Sticks;
import dev.fpvdrone.entity.DroneEntity;
import dev.fpvdrone.entity.HoopEntity;
import dev.fpvdrone.item.DroneItem;
import dev.fpvdrone.network.DronePayloads.Crash.Into;
import dev.fpvdrone.network.DronePayloads;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import dev.fpvdrone.ModSounds;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Flies the local player's drone: reads the sticks, runs the physics and moves the camera. */
public final class DronePilot {
	private static final Logger LOGGER = LoggerFactory.getLogger("fpvdrone/flight");
	private static final int LAUNCH_TIMEOUT_TICKS = 60;
	private static final double CAMERA_HEIGHT = 0.08;
	private static final float CAMERA_TILT = (float) Math.toRadians(25);
	private static final Sticks HOVER = new Sticks(0.5f, 0, 0, 0);
	/** Hits slower than this, in m/s, do no harm. */
	private static final double SAFE_IMPACT = 5;
	/** Durability lost per m/s above the safe speed. The drone has 100. */
	private static final double DAMAGE_PER_SPEED = 2.5;
	private static final int WATER_DAMAGE = 35;
	/**
	 * How far the drone may sink into something before it counts as stuck inside it. Pressing against
	 * a surface can leave a tiny overlap, and that must not let the drone slip through.
	 */
	private static final double OVERLAP_ALLOWED = 0.02;
	/** Hoop cubes feel this much bigger to the drone than they look, so close passes don't seem to clip. */
	private static final double HOOP_MARGIN = 0.04;
	/** Hits slower than this, in m/s, don't shake the camera. */
	private static final double SHAKE_IMPACT = 1.5;
	private static final double SHAKE_SECONDS = 0.35;
	private static final float SHAKE_DEGREES = 3.5f;

	private static DronePilot instance;

	private final Minecraft minecraft = Minecraft.getInstance();
	private final ControllerInput controller;
	private final ControllerConfig config;
	private final KeyMapping calibrateKey;
	private int launchTicksLeft;
	private DroneEntity drone;
	private DroneFlight flight;
	private Sticks sticks = HOVER;
	private long lastFrame;
	private int lastHurtTime;
	private List<VoxelShape> obstacles = List.of();
	private int unsentDamage;
	private Into crashedInto = Into.SOMETHING;
	private String crashMessage;
	private final CourseTimer timer = new CourseTimer();
	private long shakeStart;
	private float shakeStrength;

	public DronePilot(ControllerInput controller, ControllerConfig config, KeyMapping calibrateKey) {
		this.controller = controller;
		this.config = config;
		this.calibrateKey = calibrateKey;
		instance = this;
	}

	/** The running flight, or null when the player is not flying. For use by mixins. */
	public static DronePilot flying() {
		return instance != null && instance.isFlying() ? instance : null;
	}

	/** The drone being flown, or null. */
	public DroneEntity drone() {
		return drone;
	}

	/** Switches endless laps on or off. Switched off mid-run, the lap being flown becomes the last. */
	public void toggleEndless(KeyMapping key) {
		boolean endless = !timer.endless();
		timer.setEndless(endless);
		tell(endless ? Component.translatable("fpvdrone.course.endless_on", key.getTranslatedKeyMessage())
				: Component.translatable("fpvdrone.course.endless_off"));
	}

	public boolean isFlying() {
		return drone != null;
	}

	public DroneFlight flight() {
		return flight;
	}

	public Sticks sticks() {
		return sticks;
	}

	/** The sticks as they are right now, for the display, so it never trails behind the drone. */
	public Sticks liveSticks() {
		StickMapping mapping = config.mappingFor(controller);
		if (mapping == null) {
			return sticks;
		}
		controller.poll();
		return mapping.read(controller);
	}

	/** How much of the drone is left, from 1 (new) to 0 (about to break). */
	public float health() {
		ItemStack stack = drone == null ? ItemStack.EMPTY : drone.item();
		if (stack.isEmpty() || stack.getMaxDamage() == 0) {
			return 0;
		}
		return 1 - (float) (stack.getDamageValue() + unsentDamage) / stack.getMaxDamage();
	}

	public CourseTimer timer() {
		return timer;
	}

	public boolean hasController() {
		return config.mappingFor(controller) != null;
	}

	public double distance() {
		return minecraft.player == null ? 0 : horizontalDistance(minecraft.player.position());
	}

	/** From 1 next to the player to 0 where the world around them stops being loaded. */
	public double signal() {
		double range = (minecraft.options.getEffectiveRenderDistance() - 1.5) * 16;
		return Math.clamp(1 - distance() / range, 0.0, 1.0);
	}

	/** Called when the player right-clicks a resting drone with the FPV controller. */
	public void launch(DroneEntity target) {
		if (isFlying() || launchTicksLeft > 0 || minecraft.player == null) {
			return;
		}
		if (!DroneItem.wearsGoggles(minecraft.player)) {
			tell(Component.translatable("fpvdrone.flight.need_goggles"));
		} else if (target.hasPilot()) {
			tell(Component.translatable("fpvdrone.flight.busy"));
		} else if (!controller.isConnected()) {
			tell(Component.translatable("fpvdrone.flight.no_controller"));
		} else if (!hasController()) {
			tell(Component.translatable("fpvdrone.flight.not_calibrated", calibrateKey.getTranslatedKeyMessage()));
		} else {
			launchTicksLeft = LAUNCH_TIMEOUT_TICKS;
			ClientPlayNetworking.send(new DronePayloads.Launch(target.getId()));
		}
	}

	/** Called when the player right-clicks a resting drone with an empty hand. */
	public void hint() {
		tell(Component.translatable("fpvdrone.drone.hint"));
	}

	public void tick() {
		if (minecraft.level == null || minecraft.player == null) {
			forget();
			return;
		}
		if (launchTicksLeft > 0) {
			launchTicksLeft--;
			takeOverLaunchedDrone();
		}
		if (!isFlying()) {
			return;
		}

		if (unsentDamage > 0) {
			ClientPlayNetworking.send(new DronePayloads.Crash(unsentDamage, crashedInto));
			unsentDamage = 0;
			crashedInto = Into.SOMETHING;
		}
		if (crashMessage != null) {
			comeBack(crashMessage);
			return;
		}

		int hurtTime = minecraft.player.hurtTime;
		boolean hurt = hurtTime > lastHurtTime;
		lastHurtTime = hurtTime;

		if (minecraft.options.keyShift.consumeClick() || !minecraft.player.isAlive()) {
			comeBack(null);
		} else if (hurt) {
			comeBack("fpvdrone.flight.hurt");
		} else if (drone.isRemoved() && health() <= 0) {
			comeBack("fpvdrone.flight.broke");
		} else if (drone.isRemoved() || drone.level() != minecraft.level || signal() <= 0) {
			comeBack("fpvdrone.flight.lost_signal");
		} else {
			ClientPlayNetworking.send(new DronePayloads.Move(drone.position(), new Quaternionf(flight.orientation())));
		}
	}

	private void takeOverLaunchedDrone() {
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity instanceof DroneEntity candidate && candidate.isPilot(minecraft.player)) {
				launchTicksLeft = 0;
				start(candidate);
				return;
			}
		}
	}

	private void start(DroneEntity launched) {
		Vec3 position = launched.position();
		flight = new DroneFlight(new Vector3d(position.x, position.y, position.z),
				Math.PI - Math.toRadians(launched.getYRot()));
		lastHurtTime = minecraft.player.hurtTime;
		lastFrame = System.nanoTime();
		unsentDamage = 0;
		crashedInto = Into.SOMETHING;
		crashMessage = null;
		timer.cancel();
		shakeStrength = 0;
		drone = launched;
		minecraft.setCameraEntity(launched);
		while (minecraft.options.keyShift.consumeClick()) {
			// Forget sneaking from before the launch.
		}
	}

	private void comeBack(String reason) {
		ClientPlayNetworking.send(new DronePayloads.Recall());
		forget();
		if (reason != null) {
			tell(Component.translatable(reason));
		}
	}

	private void forget() {
		launchTicksLeft = 0;
		if (drone == null) {
			return;
		}
		if (minecraft.player != null && minecraft.getCameraEntity() == drone) {
			minecraft.setCameraEntity(minecraft.player);
		}
		drone = null;
		flight = null;
	}

	private void tell(Component message) {
		minecraft.gui.hud.setOverlayMessage(message, false);
	}

	/** Runs once per drawn frame, before the camera is placed, so flying is as smooth as the frame rate. */
	public void frame() {
		long now = System.nanoTime();
		double seconds = (now - lastFrame) / 1e9;
		lastFrame = now;
		if (minecraft.isPaused() || drone.isRemoved() || crashMessage != null) {
			return;
		}

		controller.poll();
		StickMapping mapping = config.mappingFor(controller);
		sticks = mapping == null ? HOVER : mapping.read(controller);
		// Without a controller the drone levels out and hovers until it comes back.
		Mode mode = mapping == null ? Mode.EASY : Mode.ACRO;
		if (flight.mode() != mode) {
			flight.setMode(mode);
		}
		if (mapping != null) {
			// Flying with the controller is playing, so Minecraft must not drop to its idle frame rate.
			minecraft.getFramerateLimitTracker().onInputReceived();
		}

		Vec3 before = center();
		obstacles = obstaclesAround(seconds);
		flight.advance(seconds, sticks, this::moveThroughWorld);
		Vec3 after = center();
		checkHoops(before, after);
		checkHits();

		Vector3d position = flight.position();
		drone.setPos(position.x, position.y, position.z);
		drone.setYRot((float) Math.toDegrees(Math.PI - flight.heading()));
		drone.setOrientation(flight.orientation());
		drone.setOldPosAndRot();
	}

	private AABB boxAt(Vector3d position) {
		return drone.getDimensions(drone.getPose()).makeBoundingBox(position.x, position.y, position.z);
	}

	private Vec3 center() {
		return boxAt(flight.position()).getCenter();
	}

	/**
	 * Players, mobs, boats, other drones and hoops the drone could hit this frame. Things it already
	 * overlaps are left out, so it can always get free.
	 */
	private List<VoxelShape> obstaclesAround(double seconds) {
		AABB box = boxAt(flight.position());
		Vector3d velocity = flight.velocity();
		double reach = Math.min(seconds, 0.1);
		AABB area = box.expandTowards(velocity.x * reach, velocity.y * reach, velocity.z * reach).inflate(0.5);
		List<VoxelShape> shapes = new ArrayList<>();
		for (Entity entity : drone.level().getEntities(drone, area, entity -> entity.isAlive() && !entity.isSpectator())) {
			if (entity instanceof HoopEntity hoop) {
				for (AABB part : hoop.ringBoxes(HOOP_MARGIN)) {
					if (part.intersects(area) && !part.intersects(box.deflate(OVERLAP_ALLOWED))) {
						shapes.add(Shapes.create(part));
					}
				}
			} else if ((entity instanceof LivingEntity || entity instanceof DroneEntity || entity.canBeCollidedWith(drone))
					&& !entity.getBoundingBox().intersects(box.deflate(OVERLAP_ALLOWED))) {
				shapes.add(Shapes.create(entity.getBoundingBox()));
			}
		}
		return shapes;
	}

	/** Lights up and chimes each hoop the drone flew through. */
	private void checkHoops(Vec3 from, Vec3 to) {
		AABB path = new AABB(from, to).inflate(3);
		for (Entity entity : drone.level().getEntities(drone, path, entity -> entity instanceof HoopEntity)) {
			HoopEntity hoop = (HoopEntity) entity;
			Vec3 center = hoop.center();
			Vec3 facing = hoop.facing();
			double before = from.subtract(center).dot(facing);
			double after = to.subtract(center).dot(facing);
			if (before == after || Math.signum(before) == Math.signum(after) && after != 0) {
				continue;
			}
			Vec3 crossing = from.lerp(to, before / (before - after));
			if (crossing.distanceTo(center) < hoop.size().openingRadius()) {
				hoop.flash();
				passedThrough(hoop, center);
			}
		}
	}

	/** Starts, advances or finishes a timed lap, and chimes. */
	private void passedThrough(HoopEntity hoop, Vec3 at) {
		int index = Course.indexOf(hoop);
		if (Course.isComplete() && index == 0 && timer.running() && timer.expectsFinish()) {
			timer.finish();
			if (timer.lastWasBest()) {
				celebrate(at);
			} else {
				chime(at, SoundEvents.PLAYER_LEVELUP, 1.2f);
			}
		} else if (Course.isComplete() && index == 0 && !timer.running()) {
			// Through the start: a new run begins. While one is running, the start only counts as the finish.
			timer.start(hoop.getUUID(), Course.hoops().size());
			chime(at, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f);
		} else if (timer.running() && index == timer.next()) {
			timer.advance();
			chime(at, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f);
		} else if (timer.running() && index >= 0) {
			// A course hoop, but not the next one.
			chime(at, ModSounds.HOOP_WRONG, 0.9f);
		} else {
			chime(at, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0f);
		}
	}

	/** A beaten record: a fanfare and fireworks over the finish hoop. */
	private void celebrate(Vec3 at) {
		minecraft.level.playLocalSound(at.x, at.y, at.z, ModSounds.NEW_BEST, SoundSource.PLAYERS, 1, 1, false);
		IntList gold = IntList.of(0xFFD700, 0xFFAA00, 0xFFFF55);
		IntList cyan = IntList.of(0x3CCBE3, 0xA6F0F8, 0xFFFFFF);
		minecraft.level.createFireworks(at.x, at.y + 1.5, at.z, 0, 0, 0, List.of(
				new FireworkExplosion(FireworkExplosion.Shape.LARGE_BALL, gold, IntList.of(0xFFFFFF), true, true)), false);
		minecraft.level.createFireworks(at.x - 1.2, at.y + 2.2, at.z, 0, 0, 0, List.of(
				new FireworkExplosion(FireworkExplosion.Shape.STAR, cyan, IntList.of(), true, false)), false);
		minecraft.level.createFireworks(at.x + 1.2, at.y + 2.2, at.z, 0, 0, 0, List.of(
				new FireworkExplosion(FireworkExplosion.Shape.BURST, gold, IntList.of(), false, true)), false);
	}

	private void chime(Vec3 at, net.minecraft.sounds.SoundEvent sound, float pitch) {
		minecraft.level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, 0.8f, pitch, false);
	}

	/** Hard hits wear the drone down, and water or lava ends the flight. */
	private void checkHits() {
		double impact = flight.takeHardestImpact();
		if (impact > SHAKE_IMPACT) {
			shake((float) Math.min(1, impact / 15));
			// Light bumps tick quietly and high; hard crashes are loud and deep.
			float hardness = (float) Math.min(1, impact / 15);
			Vector3d at = flight.position();
			minecraft.level.playLocalSound(at.x, at.y, at.z, ModSounds.DRONE_CRASH, SoundSource.PLAYERS,
					0.3f + 0.7f * hardness, 1.25f - 0.4f * hardness, false);
		}
		if (impact > SAFE_IMPACT) {
			damage((int) Math.ceil((impact - SAFE_IMPACT) * DAMAGE_PER_SPEED), Into.SOMETHING);
		}

		Into liquid = liquidTouching(boxAt(flight.position()));
		if (liquid == Into.WATER) {
			damage(WATER_DAMAGE, liquid);
			shake(1);
			crash("fpvdrone.flight.water");
		} else if (liquid == Into.LAVA) {
			damage(Integer.MAX_VALUE / 2, liquid);
			crash("fpvdrone.flight.lava");
		}
		if (health() <= 0) {
			crash("fpvdrone.flight.broke");
		}
	}

	/** Shakes the camera, from 0 (not at all) to 1 (hard crash). A stronger shake replaces a weaker one. */
	private void shake(float strength) {
		if (strength >= currentShake()) {
			shakeStrength = strength;
			shakeStart = System.nanoTime();
		}
	}

	private float currentShake() {
		double seconds = (System.nanoTime() - shakeStart) / 1e9;
		if (seconds >= SHAKE_SECONDS) {
			return 0;
		}
		double fade = 1 - seconds / SHAKE_SECONDS;
		return (float) (shakeStrength * fade * fade);
	}

	private void damage(int amount, Into into) {
		unsentDamage = Math.min(unsentDamage + amount, Integer.MAX_VALUE / 2);
		if (into != Into.SOMETHING) {
			crashedInto = into;
		}
	}

	/** Ends the flight at the next tick. Not right away, because this runs while the camera is being placed. */
	private void crash(String message) {
		if (crashMessage == null) {
			crashMessage = message;
		}
	}

	private Into liquidTouching(AABB box) {
		BlockPos low = BlockPos.containing(box.minX, box.minY, box.minZ);
		BlockPos high = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
		for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
			FluidState fluid = drone.level().getFluidState(pos);
			if (!fluid.isEmpty() && pos.getY() + fluid.getHeight(drone.level(), pos) > box.minY) {
				return fluid.is(FluidTags.LAVA) ? Into.LAVA : Into.WATER;
			}
		}
		return null;
	}

	private Vector3d moveThroughWorld(Vector3d position, Vector3d wanted) {
		AABB box = boxAt(position);
		Vec3 moved = Entity.collideBoundingBox(drone, new Vec3(wanted.x, wanted.y, wanted.z), box, drone.level(), obstacles);
		return new Vector3d(moved.x, moved.y, moved.z);
	}

	public Vec3 cameraPosition() {
		Vector3f up = flight.orientation().transform(new Vector3f(0, 0.05f, 0));
		Vector3d position = flight.position();
		return new Vec3(position.x + up.x, position.y + CAMERA_HEIGHT - 0.05 + up.y, position.z + up.z);
	}

	public Quaternionf cameraRotation() {
		Quaternionf rotation = new Quaternionf(flight.orientation()).rotateX(CAMERA_TILT);
		float shake = currentShake();
		if (shake > 0) {
			double t = (System.nanoTime() - shakeStart) / 1e9;
			float amount = (float) Math.toRadians(SHAKE_DEGREES) * shake;
			rotation.rotateX(amount * (float) Math.sin(t * 61))
					.rotateZ(amount * (float) Math.sin(t * 47 + 1))
					.rotateY(amount * 0.5f * (float) Math.sin(t * 73 + 2));
		}
		return rotation;
	}

	private double horizontalDistance(Vec3 from) {
		return Math.hypot(flight.position().x - from.x, flight.position().z - from.z);
	}
}
