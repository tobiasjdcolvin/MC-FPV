package dev.fpvdrone.item;

import java.util.EnumMap;
import java.util.Map;

import dev.fpvdrone.entity.HoopEntity;
import dev.fpvdrone.entity.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Places a hoop standing on the block you click, facing the way you look. */
public class HoopItem extends Item {
	private static final float ROTATION_STEP = 15;
	private static final Map<HoopEntity.Size, Item> BY_SIZE = new EnumMap<>(HoopEntity.Size.class);

	private final HoopEntity.Size size;

	public HoopItem(HoopEntity.Size size, Properties properties) {
		super(properties);
		this.size = size;
		BY_SIZE.put(size, this);
	}

	public static Item forSize(HoopEntity.Size size) {
		return BY_SIZE.get(size);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getLevel() instanceof ServerLevel level) {
			BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
			float yaw = Math.round(context.getRotation() / ROTATION_STEP) * ROTATION_STEP;
			HoopEntity hoop = new HoopEntity(ModEntities.HOOP, level);
			hoop.setSize(size);
			hoop.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
			level.addFreshEntity(hoop);
			hoop.playSound(SoundEvents.SCAFFOLDING_PLACE, 1, 1);
			context.getItemInHand().consume(1, context.getPlayer());
		}
		return InteractionResult.SUCCESS;
	}
}
