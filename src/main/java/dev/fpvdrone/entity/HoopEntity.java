package dev.fpvdrone.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.fpvdrone.item.CourseMarkerItem;
import dev.fpvdrone.item.HoopItem;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A ring standing upright for the drone to fly through. Its position is the bottom of the ring,
 * and it faces the way its yaw points.
 */
public class HoopEntity extends Entity {
	/** How far one right-click raises or lowers a hoop. */
	private static final double HEIGHT_STEP = 0.5;
	private static final int FLASH_TICKS = 15;

	private static final EntityDataAccessor<Integer> SIZE =
			SynchedEntityData.defineId(HoopEntity.class, EntityDataSerializers.INT);
	/** Place in the course, from 1; 0 when the hoop is not part of it. */
	private static final EntityDataAccessor<Integer> ORDER =
			SynchedEntityData.defineId(HoopEntity.class, EntityDataSerializers.INT);
	/** How far around a player the course is looked for. */
	public static final double COURSE_RANGE = 256;

	/**
	 * Hoops are built from small cubes on a grid, like a circle drawn in pixels, so they match the
	 * blocky look of the game. The grid lies across the hoop, with the hoop's middle at a cube corner.
	 */
	public enum Size {
		SMALL(0.6, 0.125, 8, "red"),
		MEDIUM(1.6, 0.25, 12, "orange"),
		LARGE(3.4, 0.25, 16, "blue");

		/** Width of the ring, in cubes. */
		private static final double RING_WIDTH = 1.6;

		/** Distance from the middle of the hoop to the middle of the ring. */
		public final double radius;
		/** Edge length of one cube. A whole number of them fits in a block. */
		public final double cube;
		public final int stripes;
		/** Wool color for the colored stripes; the others are white wool. */
		public final String color;
		private final List<Cube> cubes = new ArrayList<>();
		private final Set<Long> occupied = new HashSet<>();
		private final double bottom;

		Size(double radius, double cube, int stripes, String color) {
			this.radius = radius;
			this.cube = cube;
			this.stripes = stripes;
			this.color = color;
			int reach = (int) Math.ceil(outerRadius() / cube) + 1;
			int lowest = 0;
			for (int x = -reach; x < reach; x++) {
				for (int y = -reach; y < reach; y++) {
					double centerX = (x + 0.5) * cube;
					double centerY = (y + 0.5) * cube;
					if (Math.abs(Math.hypot(centerX, centerY) - radius) <= RING_WIDTH * cube / 2) {
						double turn = (Math.atan2(centerY, centerX) + Math.PI) / (2 * Math.PI);
						boolean outer = Math.hypot(centerX, centerY) > radius;
						cubes.add(new Cube(x, y, (int) (turn * stripes) % 2 == 0, outer));
						occupied.add(key(x, y));
						lowest = Math.min(lowest, y);
					}
				}
			}
			bottom = -lowest * cube;
		}

		private static long key(int x, int y) {
			return ((long) x << 32) | (y & 0xFFFFFFFFL);
		}

		public List<Cube> cubes() {
			return cubes;
		}

		public boolean has(int x, int y) {
			return occupied.contains(key(x, y));
		}

		/** Height of the hoop's middle above its lowest cube. */
		public double centerHeight() {
			return bottom;
		}

		public double outerRadius() {
			return radius + (RING_WIDTH / 2 + 1) * cube;
		}

		/** How far from the middle the drone can pass without touching the ring. */
		public double openingRadius() {
			return radius - RING_WIDTH * cube / 2;
		}
	}

	/**
	 * One cube of a hoop, at grid position x (sideways) and y (up). Colored or white, and on the outer
	 * or inner half of the ring.
	 */
	public record Cube(int x, int y, boolean colored, boolean outer) {
	}

	private int flashTicks;

	public HoopEntity(EntityType<? extends HoopEntity> type, Level level) {
		super(type, level);
		// The entity starts with its type's placeholder size; medium hoops never get a size update
		// because medium is the default, so set the real size now.
		refreshDimensions();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SIZE, Size.MEDIUM.ordinal());
		builder.define(ORDER, 0);
	}

	public Size size() {
		Size[] sizes = Size.values();
		return sizes[Math.clamp(entityData.get(SIZE), 0, sizes.length - 1)];
	}

	public void setSize(Size size) {
		entityData.set(SIZE, size.ordinal());
		refreshDimensions();
	}

	public int order() {
		return entityData.get(ORDER);
	}

	public void setOrder(int order) {
		entityData.set(ORDER, order);
	}

	/** Wool color of the colored cubes. */
	public String color() {
		return size().color;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (SIZE.equals(accessor)) {
			refreshDimensions();
		}
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		float diameter = (float) size().outerRadius() * 2;
		return EntityDimensions.fixed(diameter, (float) (size().centerHeight() + size().outerRadius()));
	}

	public Vec3 center() {
		return position().add(0, size().centerHeight(), 0);
	}

	/** The direction you fly through the hoop. */
	public Vec3 facing() {
		double yaw = Math.toRadians(getYRot());
		return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
	}

	/**
	 * Adds the cubes of nearby hoops to what a moving entity bumps into, so players and mobs cannot
	 * walk through a hoop's ring. They can still walk through its opening.
	 */
	public static List<VoxelShape> addCollisions(Level level, Entity entity, AABB area, List<VoxelShape> shapes) {
		if (entity instanceof HoopEntity || entity instanceof DroneEntity) {
			return shapes;
		}
		List<HoopEntity> hoops = level.getEntities(EntityTypeTest.forClass(HoopEntity.class), area, hoop -> !hoop.isRemoved());
		if (hoops.isEmpty()) {
			return shapes;
		}
		AABB inside = entity.getBoundingBox().deflate(0.02);
		List<VoxelShape> all = new ArrayList<>(shapes);
		for (HoopEntity hoop : hoops) {
			for (AABB box : hoop.ringBoxes(0)) {
				if (box.intersects(area) && !box.intersects(inside)) {
					all.add(Shapes.create(box));
				}
			}
		}
		return all;
	}

	/**
	 * The hoop's cubes as boxes, for things to bump into. The opening stays clear.
	 *
	 * @param grow how much bigger than the drawn cubes to make them, on each side
	 */
	public List<AABB> ringBoxes(double grow) {
		Size size = size();
		Vec3 center = center();
		double yaw = Math.toRadians(getYRot());
		double rightX = Math.cos(yaw);
		double rightZ = Math.sin(yaw);
		List<AABB> boxes = new ArrayList<>(size.cubes().size());
		for (Cube cube : size.cubes()) {
			double sideways = (cube.x() + 0.5) * size.cube;
			Vec3 point = center.add(rightX * sideways, (cube.y() + 0.5) * size.cube, rightZ * sideways);
			boxes.add(AABB.ofSize(point, size.cube + 2 * grow, size.cube + 2 * grow, size.cube + 2 * grow));
		}
		return boxes;
	}

	/** Lights the hoop up for a moment, when the drone flies through. */
	public void flash() {
		flashTicks = FLASH_TICKS;
	}

	/** From 1 just after the drone flew through, fading to 0. */
	public float flashAmount(float partialTick) {
		return flashTicks <= 0 ? 0 : Math.max(0, flashTicks - partialTick) / FLASH_TICKS;
	}

	@Override
	public void tick() {
		super.tick();
		if (flashTicks > 0) {
			flashTicks--;
		}
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/** Punching a hoop picks it up. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isRemoved() || !(source.getEntity() instanceof Player player)) {
			return false;
		}
		if (!player.hasInfiniteMaterials()) {
			spawnAtLocation(level, getPickResult());
		}
		playSound(SoundEvents.SCAFFOLDING_PLACE, 1, 0.8f);
		discard();
		return true;
	}

	/** Right-click raises the hoop; sneaking while right-clicking lowers it. */
	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (player.getItemInHand(hand).getItem() instanceof CourseMarkerItem) {
			if (!level().isClientSide()) {
				CourseMarkerItem.toggle(this, player);
			}
			return InteractionResult.SUCCESS;
		}
		if (!level().isClientSide()) {
			double step = player.isSecondaryUseActive() ? -HEIGHT_STEP : HEIGHT_STEP;
			setPos(getX(), getY() + step, getZ());
			playSound(SoundEvents.SCAFFOLDING_PLACE, 0.6f, step > 0 ? 1.3f : 0.9f);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(HoopItem.forSize(size()));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		Size[] sizes = Size.values();
		setSize(sizes[Math.clamp(input.getIntOr("size", Size.MEDIUM.ordinal()), 0, sizes.length - 1)]);
		setOrder(Math.max(0, input.getIntOr("order", 0)));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("size", size().ordinal());
		output.putInt("order", order());
	}
}
