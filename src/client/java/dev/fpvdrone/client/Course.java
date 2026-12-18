package dev.fpvdrone.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import dev.fpvdrone.entity.HoopEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** The numbered hoops around the player, in course order. Refreshed every tick. */
public final class Course {
	private static List<HoopEntity> hoops = List.of();

	private Course() {
	}

	public static void refresh(Minecraft minecraft) {
		if (minecraft.level == null || minecraft.player == null) {
			hoops = List.of();
			return;
		}
		List<HoopEntity> found = new ArrayList<>();
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity instanceof HoopEntity hoop && hoop.order() > 0 && !hoop.isRemoved()
					&& hoop.distanceTo(minecraft.player) < HoopEntity.COURSE_RANGE) {
				found.add(hoop);
			}
		}
		found.sort(Comparator.comparingInt(HoopEntity::order));
		hoops = found;
	}

	/** The course hoops in order; the first is the start and finish. */
	public static List<HoopEntity> hoops() {
		return hoops;
	}

	/** A hoop's place in the course from 0, or -1 if it is not in it. */
	public static int indexOf(HoopEntity hoop) {
		return hoops.indexOf(hoop);
	}

	/** Whether there is a lap to fly: the start and finish hoop, and at least one other. */
	public static boolean isComplete() {
		return hoops.size() >= 2;
	}
}
