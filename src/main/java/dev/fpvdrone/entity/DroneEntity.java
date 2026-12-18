package dev.fpvdrone.entity;

import java.util.function.Consumer;

import dev.fpvdrone.item.ModItems;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

/**
 * A drone set down in the world. Right-clicking it with an FPV controller flies it; the pilot's
 * game then moves it and tells the server where it is. When nobody flies it, it falls and rests.
 */
public class DroneEntity extends Entity {
	private static final double GRAVITY = 0.08;
	private static final double AIR_DRAG = 0.98;
	private static final double GROUND_FRICTION = 0.5;

	private static final EntityDataAccessor<Integer> PILOT =
			SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Quaternionfc> ORIENTATION =
			SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.QUATERNION);
	/** The drone item, with its durability and name. */
	private static final EntityDataAccessor<ItemStack> ITEM =
			SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.ITEM_STACK);

	/** Set by the client, which knows whether a real controller is ready. */
	private static Consumer<DroneEntity> flyHook = drone -> {
	};
	private static Runnable hintHook = () -> {
	};

	private Quaternionf previousOrientation = new Quaternionf();
	private Quaternionf currentOrientation = new Quaternionf();

	public DroneEntity(EntityType<? extends DroneEntity> type, Level level) {
		super(type, level);
	}

	/** What the client does when the player right-clicks a drone with a controller, or with an empty hand. */
	public static void setClientHooks(Consumer<DroneEntity> fly, Runnable hint) {
		flyHook = fly;
		hintHook = hint;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(PILOT, -1);
		builder.define(ORIENTATION, new Quaternionf());
		builder.define(ITEM, ItemStack.EMPTY);
	}

	public void setPilot(Player player) {
		entityData.set(PILOT, player.getId());
	}

	public boolean hasPilot() {
		return entityData.get(PILOT) >= 0;
	}

	public boolean isPilot(Player player) {
		return entityData.get(PILOT) == player.getId();
	}

	/** Ends the flight: the drone levels out and drops wherever it is. */
	public void land() {
		entityData.set(PILOT, -1);
		setOrientation(new Quaternionf().rotationY((float) (Math.PI - Math.toRadians(getYRot()))));
		setDeltaMovement(Vec3.ZERO);
	}

	public ItemStack item() {
		ItemStack item = entityData.get(ITEM);
		return item.isEmpty() ? new ItemStack(ModItems.DRONE) : item;
	}

	public void setItem(ItemStack item) {
		entityData.set(ITEM, item.copyWithCount(1));
	}

	public void setOrientation(Quaternionfc orientation) {
		entityData.set(ORIENTATION, new Quaternionf(orientation));
	}

	/** Orientation for drawing, smoothed between ticks. */
	public Quaternionf orientation(float partialTick) {
		return previousOrientation.slerp(currentOrientation, partialTick, new Quaternionf());
	}

	@Override
	public void tick() {
		super.tick();
		previousOrientation = currentOrientation;
		currentOrientation = new Quaternionf(entityData.get(ORIENTATION));
		if (!level().isClientSide() && !hasPilot()) {
			fall();
		}
	}

	private void fall() {
		setDeltaMovement(getDeltaMovement().add(0, -GRAVITY, 0));
		move(MoverType.SELF, getDeltaMovement());
		double keep = onGround() ? GROUND_FRICTION : AIR_DRAG;
		setDeltaMovement(getDeltaMovement().multiply(keep, AIR_DRAG, keep));
	}

	/** Keeps the server's slightly older positions from pulling the drone back for its pilot. */
	@Override
	protected boolean isLocalClientAuthoritative() {
		return level().getEntity(entityData.get(PILOT)) instanceof Player player && player.isLocalPlayer();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/** Punching a resting drone picks it up. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isRemoved() || hasPilot() || !(source.getEntity() instanceof Player player)) {
			return false;
		}
		if (!player.hasInfiniteMaterials() && !player.getInventory().add(item())) {
			spawnAtLocation(level, item());
		}
		playSound(SoundEvents.ITEM_PICKUP, 0.6f, 1.2f);
		discard();
		return true;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		ItemStack held = player.getItemInHand(hand);
		if (held.is(ModItems.CONTROLLER)) {
			if (level().isClientSide()) {
				flyHook.accept(this);
			}
			return InteractionResult.SUCCESS;
		}
		if (held.isEmpty() && hand == InteractionHand.MAIN_HAND && level().isClientSide()) {
			hintHook.run();
		}
		return InteractionResult.PASS;
	}

	@Override
	public ItemStack getPickResult() {
		return item();
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		input.read("item", ItemStack.CODEC).ifPresent(this::setItem);
		input.read("orientation", ExtraCodecs.QUATERNIONF)
				.ifPresent(this::setOrientation);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.store("item", ItemStack.CODEC, item());
		output.store("orientation", ExtraCodecs.QUATERNIONF, new Quaternionf(entityData.get(ORIENTATION)));
	}
}
