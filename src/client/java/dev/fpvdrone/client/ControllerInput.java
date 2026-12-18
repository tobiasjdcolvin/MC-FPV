package dev.fpvdrone.client;

import java.nio.IntBuffer;

import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLJoystick;
import org.lwjgl.sdl.SDLStdinc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Reads a USB joystick through SDL, which Minecraft already ships. Prefers a DJI controller. */
public final class ControllerInput {
	private static final Logger LOGGER = LoggerFactory.getLogger("fpvdrone/controller");
	private static final int POLLS_BETWEEN_SEARCHES = 20;

	private boolean started;
	private boolean unavailable;
	private int pollsUntilSearch;
	private long joystick;
	private String name = "";
	private float[] axes = new float[0];
	private boolean[] buttons = new boolean[0];

	/** Refreshes all values. Call once per client tick. */
	public void poll() {
		if (unavailable || !start()) {
			return;
		}

		SDLJoystick.SDL_UpdateJoysticks();

		if (joystick != 0 && !SDLJoystick.SDL_JoystickConnected(joystick)) {
			LOGGER.info("Controller disconnected: {}", name);
			close();
		}

		if (joystick == 0 && --pollsUntilSearch <= 0) {
			pollsUntilSearch = POLLS_BETWEEN_SEARCHES;
			search();
		}

		if (joystick != 0) {
			read();
		}
	}

	public boolean isConnected() {
		return joystick != 0;
	}

	public String name() {
		return name;
	}

	public int axisCount() {
		return axes.length;
	}

	/** Axis position from -1 to 1. */
	public float axis(int index) {
		return axes[index];
	}

	/** A copy of all axis positions. */
	public float[] axes() {
		return axes.clone();
	}

	public int buttonCount() {
		return buttons.length;
	}

	public boolean button(int index) {
		return buttons[index];
	}

	private boolean start() {
		if (!started) {
			if (!SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_JOYSTICK)) {
				LOGGER.error("Could not start joystick support: {}", SDLError.SDL_GetError());
				unavailable = true;
				return false;
			}
			started = true;
		}
		return true;
	}

	private void search() {
		IntBuffer ids = SDLJoystick.SDL_GetJoysticks();
		if (ids == null) {
			return;
		}

		try {
			int chosen = 0;
			for (int i = ids.position(); i < ids.limit(); i++) {
				int id = ids.get(i);
				String candidate = SDLJoystick.SDL_GetJoystickNameForID(id);
				if (candidate != null && candidate.contains("DJI")) {
					chosen = id;
					break;
				}
				if (chosen == 0) {
					chosen = id;
				}
			}
			if (chosen != 0) {
				open(chosen);
			}
		} finally {
			SDLStdinc.SDL_free(ids);
		}
	}

	private void open(int id) {
		joystick = SDLJoystick.SDL_OpenJoystick(id);
		if (joystick == 0) {
			LOGGER.warn("Could not open controller: {}", SDLError.SDL_GetError());
			return;
		}

		String reported = SDLJoystick.SDL_GetJoystickName(joystick);
		name = reported == null ? "Unknown controller" : reported;
		axes = new float[Math.max(0, SDLJoystick.SDL_GetNumJoystickAxes(joystick))];
		buttons = new boolean[Math.max(0, SDLJoystick.SDL_GetNumJoystickButtons(joystick))];
		LOGGER.info("Controller connected: {} ({} axes, {} buttons)", name, axes.length, buttons.length);
	}

	private void read() {
		for (int i = 0; i < axes.length; i++) {
			axes[i] = Math.max(-1f, SDLJoystick.SDL_GetJoystickAxis(joystick, i) / 32767f);
		}
		for (int i = 0; i < buttons.length; i++) {
			buttons[i] = SDLJoystick.SDL_GetJoystickButton(joystick, i);
		}
	}

	private void close() {
		SDLJoystick.SDL_CloseJoystick(joystick);
		joystick = 0;
		name = "";
		axes = new float[0];
		buttons = new boolean[0];
	}
}
