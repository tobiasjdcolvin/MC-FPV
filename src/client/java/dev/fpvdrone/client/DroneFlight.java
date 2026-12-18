package dev.fpvdrone.client;

import dev.fpvdrone.client.StickMapping.Sticks;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * The flight physics. One block is one meter, and times are in seconds.
 *
 * <p>The orientation uses the camera's convention: forward is -Z, up is +Y and right is +X.
 */
public final class DroneFlight {
	private static final double GRAVITY = 9.81;
	private static final double LONGEST_STEP = 1 / 240.0;
	private static final double LONGEST_ADVANCE = 0.1;

	private static final double EASY_CLIMB = 7;
	private static final double EASY_DESCENT = 6;
	/** In easy mode the drone holds its height while the throttle is this close to the middle. */
	private static final double EASY_HOLD_ZONE = 0.08;
	private static final float EASY_TILT = (float) Math.toRadians(40);
	private static final double EASY_TURN_RATE = Math.toRadians(140);

	/** A small, light drone: full throttle pushes with about 4.5 times its weight, and it hovers at about 28%. */
	private static final double ACRO_THRUST = 45;
	private static final double ACRO_THRUST_CURVE = 1.2;
	private static final float ACRO_TILT_RATE = (float) Math.toRadians(480);
	private static final float ACRO_TURN_RATE = (float) Math.toRadians(320);
	/** Speed in m/s of the air the propellers push; climbing this fast leaves no push. */
	private static final double PROPELLER_AIR_SPEED = 25;
	/** How quickly the drone starts turning when the sticks move. */
	private static final double ACRO_REACTION = 0.015;

	private static final double MOTOR_START_THROTTLE = 0.05;
	private static final double BOUNCE = 0.25;
	private static final double SLOWEST_BOUNCE = 2.5;

	/** ACRO is normal flying. EASY levels out and holds its height, used when the controller disconnects. */
	public enum Mode {
		EASY, ACRO
	}

	/** Moves the drone's collision box and returns how far it actually got. */
	@FunctionalInterface
	public interface Mover {
		Vector3d move(Vector3d position, Vector3d wanted);
	}

	private final Vector3d position;
	private final Vector3d velocity = new Vector3d();
	private final Quaternionf orientation;
	private final Vector3f spin = new Vector3f();
	private double heading;
	private double turnRate;
	private Mode mode = Mode.ACRO;
	private boolean motorsOn;
	private boolean onGround;
	private double hardestImpact;

	/** @param heading direction in radians; 0 faces -Z and it grows when turning left */
	public DroneFlight(Vector3d position, double heading) {
		this.position = new Vector3d(position);
		this.heading = heading;
		this.orientation = new Quaternionf().rotationY((float) heading);
	}

	public Vector3d position() {
		return position;
	}

	public Vector3d velocity() {
		return velocity;
	}

	public Quaternionf orientation() {
		return orientation;
	}

	public double heading() {
		return heading;
	}

	public Mode mode() {
		return mode;
	}

	public void setMode(Mode mode) {
		this.mode = mode;
		spin.zero();
		turnRate = 0;
	}

	public boolean motorsOn() {
		return motorsOn;
	}

	/** The speed of the hardest hit since this was last called, in m/s. */
	public double takeHardestImpact() {
		double impact = hardestImpact;
		hardestImpact = 0;
		return impact;
	}

	public boolean onGround() {
		return onGround;
	}

	public void advance(double seconds, Sticks sticks, Mover mover) {
		double time = Math.min(seconds, LONGEST_ADVANCE);
		if (time <= 0) {
			return;
		}
		int steps = (int) Math.ceil(time / LONGEST_STEP);
		for (int i = 0; i < steps; i++) {
			step(time / steps, sticks, mover);
		}
	}

	private void step(double time, Sticks sticks, Mover mover) {
		if (sticks.throttle() <= MOTOR_START_THROTTLE) {
			motorsOn = true;
		}

		Vector3f up = orientation.transform(new Vector3f(0, 1, 0));
		double lift = motorsOn ? lift(sticks.throttle(), up.y) : 0;
		if (mode == Mode.ACRO) {
			// Propellers push less the faster air already flows through them, so climbs stop crisply.
			double throughProps = velocity.x * up.x + velocity.y * up.y + velocity.z * up.z;
			lift *= Math.clamp(1 - throughProps / PROPELLER_AIR_SPEED, 0.2, 1.5);
		}

		turn(time, sticks, onGround && lift <= GRAVITY);

		double drag = drag();
		velocity.add(
				(up.x * lift - velocity.x * drag) * time,
				(up.y * lift - velocity.y * drag - GRAVITY) * time,
				(up.z * lift - velocity.z * drag) * time);
		if (onGround) {
			double grip = Math.exp(-6 * time);
			velocity.x *= grip;
			velocity.z *= grip;
		}

		move(time, mover);
	}

	/** Air resistance per unit of speed. Low enough that the drone falls and carries speed like a heavy one. */
	private double drag() {
		return (mode == Mode.EASY ? 0.8 : 0.2) + 0.015 * velocity.length();
	}

	/** Upward push along the drone's own axis, as an acceleration. */
	private double lift(double throttle, double uprightness) {
		if (mode == Mode.ACRO) {
			return ACRO_THRUST * Math.pow(throttle, ACRO_THRUST_CURVE);
		}
		if (onGround && throttle < 0.5 - EASY_HOLD_ZONE) {
			return 0;
		}

		double push = throttle - 0.5;
		double range = 0.5 - EASY_HOLD_ZONE;
		double wantedClimb = 0;
		if (push > EASY_HOLD_ZONE) {
			wantedClimb = (push - EASY_HOLD_ZONE) / range * EASY_CLIMB;
		} else if (push < -EASY_HOLD_ZONE) {
			wantedClimb = (push + EASY_HOLD_ZONE) / range * EASY_DESCENT;
		}
		double correction = Math.clamp((wantedClimb - velocity.y) * 5, -GRAVITY, 14.0);
		return Math.max(0, GRAVITY + correction + velocity.y * drag()) / Math.max(uprightness, 0.5);
	}

	private void turn(double time, Sticks sticks, boolean resting) {
		if (resting) {
			spin.zero();
			turnRate = 0;
			updateHeading();
			levelOut(0, 0, time, 0.08);
		} else if (mode == Mode.EASY) {
			turnRate += (curve(sticks.yaw()) * EASY_TURN_RATE - turnRate) * blend(time, 0.08);
			heading -= turnRate * time;
			levelOut(-sticks.pitch() * EASY_TILT, -sticks.roll() * EASY_TILT, time, 0.12);
		} else {
			float blend = (float) blend(time, ACRO_REACTION);
			spin.x += (-curve(sticks.pitch()) * ACRO_TILT_RATE - spin.x) * blend;
			spin.y += (-curve(sticks.yaw()) * ACRO_TURN_RATE - spin.y) * blend;
			spin.z += (-curve(sticks.roll()) * ACRO_TILT_RATE - spin.z) * blend;
			float speed = spin.length();
			if (speed > 1e-5f) {
				orientation.rotateAxis((float) (speed * time), spin.x / speed, spin.y / speed, spin.z / speed).normalize();
			}
			updateHeading();
		}
	}

	private void levelOut(float pitch, float roll, double time, double reaction) {
		Quaternionf target = new Quaternionf().rotationY((float) heading).rotateX(pitch).rotateZ(roll);
		orientation.slerp(target, (float) blend(time, reaction)).normalize();
	}

	private void updateHeading() {
		Vector3f forward = orientation.transform(new Vector3f(0, 0, -1));
		if (Math.hypot(forward.x, forward.z) > 0.1) {
			heading = Math.atan2(-forward.x, -forward.z);
		}
	}

	private void move(double time, Mover mover) {
		Vector3d wanted = new Vector3d(velocity).mul(time);
		Vector3d actual = mover.move(new Vector3d(position), new Vector3d(wanted));
		position.add(actual);

		onGround = wanted.y < 0 && isBlocked(wanted.y, actual.y);
		double impact = 0;
		if (isBlocked(wanted.x, actual.x)) {
			impact += velocity.x * velocity.x;
		}
		if (isBlocked(wanted.y, actual.y)) {
			impact += velocity.y * velocity.y;
		}
		if (isBlocked(wanted.z, actual.z)) {
			impact += velocity.z * velocity.z;
		}
		hardestImpact = Math.max(hardestImpact, Math.sqrt(impact));
		velocity.x = afterMove(velocity.x, wanted.x, actual.x);
		velocity.y = afterMove(velocity.y, wanted.y, actual.y);
		velocity.z = afterMove(velocity.z, wanted.z, actual.z);
	}

	private static boolean isBlocked(double wanted, double actual) {
		return Math.abs(wanted - actual) > 1e-7;
	}

	private static double afterMove(double speed, double wanted, double actual) {
		if (!isBlocked(wanted, actual)) {
			return speed;
		}
		return Math.abs(speed) > SLOWEST_BOUNCE ? -speed * BOUNCE : 0;
	}

	/** Makes small stick movements a little gentler, while the full range stays available. */
	private static float curve(float stick) {
		return stick * (0.7f + 0.3f * stick * stick);
	}

	/** How much of the way to go towards a target in this time, for a given reaction time. */
	private static double blend(double time, double reaction) {
		return 1 - Math.exp(-time / reaction);
	}
}
