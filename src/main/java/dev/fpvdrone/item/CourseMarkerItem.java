package dev.fpvdrone.item;

import java.util.List;

import dev.fpvdrone.entity.HoopEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Builds a course: right-clicking hoops numbers them in the order clicked. The first is the start
 * and the finish: a lap goes through the others in order and back through it. Clicking a numbered hoop takes it out again; sneaking and using the
 * marker in the air clears the whole course.
 */
public class CourseMarkerItem extends Item {
	public CourseMarkerItem(Properties properties) {
		super(properties);
	}

	/** Adds a hoop to the end of the course, or takes it out if it is already in. */
	public static void toggle(HoopEntity hoop, Player player) {
		List<HoopEntity> course = course(hoop.level(), player);
		if (hoop.order() == 0) {
			int next = course.stream().mapToInt(HoopEntity::order).max().orElse(0) + 1;
			hoop.setOrder(next);
			player.sendOverlayMessage(Component.translatable("fpvdrone.course.added", next));
			hoop.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f, 0.8f + 0.05f * Math.min(next, 20));
		} else {
			int removed = hoop.order();
			hoop.setOrder(0);
			for (HoopEntity other : course) {
				if (other.order() > removed) {
					other.setOrder(other.order() - 1);
				}
			}
			player.sendOverlayMessage(Component.translatable("fpvdrone.course.removed", removed));
			hoop.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f, 0.8f);
		}
	}

	/** The numbered hoops around the player. */
	private static List<HoopEntity> course(Level level, Player player) {
		return level.getEntities(EntityTypeTest.forClass(HoopEntity.class),
				player.getBoundingBox().inflate(HoopEntity.COURSE_RANGE), hoop -> hoop.order() > 0);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!player.isSecondaryUseActive()) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel) {
			List<HoopEntity> course = course(level, player);
			course.forEach(hoop -> hoop.setOrder(0));
			player.sendOverlayMessage(Component.translatable("fpvdrone.course.cleared", course.size()));
		}
		return InteractionResult.SUCCESS;
	}
}
