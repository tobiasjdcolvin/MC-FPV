package dev.fpvdrone.item;

import dev.fpvdrone.entity.DroneEntity;
import dev.fpvdrone.entity.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.joml.Quaternionf;

/** Sets the drone down on the block you click, facing the way you look. */
public class DroneItem extends Item {
	public DroneItem(Properties properties) {
		super(properties);
	}

	/** Whether the player has their FPV goggles on. */
	public static boolean wearsGoggles(Player player) {
		return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GOGGLES);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getLevel() instanceof ServerLevel level) {
			BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
			float yaw = context.getRotation();
			DroneEntity drone = new DroneEntity(ModEntities.DRONE, level);
			drone.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
			drone.setOrientation(new Quaternionf().rotationY((float) (Math.PI - Math.toRadians(yaw))));
			drone.setItem(context.getItemInHand());
			if (level.noCollision(drone)) {
				level.addFreshEntity(drone);
				drone.playSound(SoundEvents.ITEM_FRAME_PLACE, 0.8f, 1.3f);
				context.getItemInHand().consume(1, context.getPlayer());
			}
		}
		return InteractionResult.SUCCESS;
	}
}
