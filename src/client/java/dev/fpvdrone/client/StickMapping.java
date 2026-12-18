package dev.fpvdrone.client;

/** Which controller axis does what. Made by {@link StickCalibrator} and saved by {@link ControllerConfig}. */
public record StickMapping(String controller, Axis throttle, Axis yaw, Axis pitch, Axis roll) {
	private static final float DEADZONE = 0.02f;

	/**
	 * One stick direction.
	 *
	 * @param index controller axis number
	 * @param rest value when the stick is let go (for the throttle, when it is all the way down)
	 * @param positive whether the axis value rises when the stick is pushed up or right
	 */
	public record Axis(int index, float rest, boolean positive) {
		private float fromRest(ControllerInput controller) {
			float moved = controller.axis(index) - rest;
			return positive ? moved : -moved;
		}
	}

	public boolean fits(ControllerInput controller) {
		int count = controller.axisCount();
		return controller.isConnected() && controller.name().equals(controller())
				&& throttle.index < count && yaw.index < count && pitch.index < count && roll.index < count;
	}

	/** Current stick positions, with up and right positive. */
	public Sticks read(ControllerInput controller) {
		float range = 1f + Math.abs(throttle.rest);
		float up = Math.clamp(throttle.fromRest(controller) / range, 0f, 1f);
		return new Sticks(up, centered(yaw, controller), centered(pitch, controller), centered(roll, controller));
	}

	private static float centered(Axis axis, ControllerInput controller) {
		float value = axis.fromRest(controller);
		return Math.abs(value) < DEADZONE ? 0f : Math.clamp(value, -1f, 1f);
	}

	/** Throttle goes from 0 (down) to 1 (up); the others from -1 to 1. */
	public record Sticks(float throttle, float yaw, float pitch, float roll) {
	}
}
