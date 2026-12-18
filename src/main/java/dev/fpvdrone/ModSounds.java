package dev.fpvdrone;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** The mod's own sounds; the files and subtitles are listed in sounds.json. */
public final class ModSounds {
	public static final SoundEvent DRONE_MOTOR = register("drone.motor").value();
	public static final SoundEvent DRONE_CONNECT = register("drone.connect").value();
	public static final SoundEvent DRONE_CRASH = register("drone.crash").value();
	public static final SoundEvent NEW_BEST = register("course.new_best").value();
	public static final SoundEvent HOOP_WRONG = register("hoop.wrong").value();
	public static final Holder<SoundEvent> GOGGLES_EQUIP = register("goggles.equip");

	private ModSounds() {
	}

	private static Holder<SoundEvent> register(String name) {
		Identifier id = FpvDrone.id(name);
		return Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void init() {
		// Loading the class registers the sounds.
	}
}
