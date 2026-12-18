package dev.fpvdrone.client;

import java.util.Arrays;

/** Works out the stick layout by watching which axis moves when the player is asked to push a stick. */
public final class StickCalibrator {
	private static final float PUSHED = 0.7f;
	private static final float OTHERS_STILL = 0.4f;
	private static final float RELEASED = 0.2f;
	private static final float THROTTLE_AT_END = 0.8f;
	private static final int HOLD_TICKS = 8;

	public enum Step {
		REST, THROTTLE, YAW, PITCH, ROLL, DONE
	}

	private final String controller;
	private final StickMapping.Axis[] found = new StickMapping.Axis[4];
	private Step step = Step.REST;
	private float[] rest = new float[0];
	private boolean waitingForRelease;
	private boolean throttleWasNotDown;
	private int candidate = -1;
	private int heldTicks;

	public StickCalibrator(String controller) {
		this.controller = controller;
	}

	public Step step() {
		return step;
	}

	/** True after a push was recognized, until the sticks (other than the throttle) are back where they started. */
	public boolean waitingForRelease() {
		return waitingForRelease;
	}

	/** True if the player has to start again because the throttle was not down at the start. */
	public boolean throttleWasNotDown() {
		return throttleWasNotDown;
	}

	/** Starts measuring, taking the current positions as the resting ones. */
	public void begin(float[] axes) {
		rest = axes.clone();
		Arrays.fill(found, null);
		throttleWasNotDown = false;
		waitingForRelease = false;
		candidate = -1;
		heldTicks = 0;
		step = Step.THROTTLE;
	}

	/** Call once per tick with the current axis values. */
	public void update(float[] axes) {
		if (step == Step.REST || step == Step.DONE || axes.length != rest.length) {
			return;
		}

		if (waitingForRelease) {
			if (allReleased(axes)) {
				waitingForRelease = false;
				step = Step.values()[step.ordinal() + 1];
			}
			return;
		}

		int pushed = pushedAxis(axes);
		heldTicks = pushed != -1 && pushed == candidate ? heldTicks + 1 : 0;
		candidate = pushed;
		if (heldTicks < HOLD_TICKS) {
			return;
		}

		if (step == Step.THROTTLE && Math.abs(rest[pushed]) < THROTTLE_AT_END) {
			throttleWasNotDown = true;
			step = Step.REST;
			return;
		}

		found[step.ordinal() - Step.THROTTLE.ordinal()] =
				new StickMapping.Axis(pushed, rest[pushed], axes[pushed] > rest[pushed]);
		candidate = -1;
		heldTicks = 0;
		waitingForRelease = true;
	}

	public StickMapping result() {
		if (step != Step.DONE) {
			throw new IllegalStateException("Calibration is not finished");
		}
		return new StickMapping(controller, found[0], found[1], found[2], found[3]);
	}

	/** The one unused axis that is clearly pushed while the others are still, or -1. */
	private int pushedAxis(float[] axes) {
		int best = -1;
		for (int i = 0; i < axes.length; i++) {
			if (isKnownThrottle(i)) {
				continue;
			}
			float moved = Math.abs(axes[i] - rest[i]);
			if (moved < OTHERS_STILL) {
				continue;
			}
			if (best != -1 || moved < PUSHED || alreadyFound(i)) {
				return -1;
			}
			best = i;
		}
		return best;
	}

	/** The throttle has no spring and drifts when its stick is pushed sideways, so it is ignored once known. */
	private boolean isKnownThrottle(int axis) {
		return found[0] != null && found[0].index() == axis;
	}

	private boolean alreadyFound(int axis) {
		for (StickMapping.Axis known : found) {
			if (known != null && known.index() == axis) {
				return true;
			}
		}
		return false;
	}

	private boolean allReleased(float[] axes) {
		for (int i = 0; i < axes.length; i++) {
			if (!isKnownThrottle(i) && Math.abs(axes[i] - rest[i]) > RELEASED) {
				return false;
			}
		}
		return true;
	}
}
