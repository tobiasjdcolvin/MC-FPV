package dev.fpvdrone.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Times a lap of the course: it starts at the first hoop, the others must be flown in order, and
 * it ends back through the first hoop. Best times are kept per course until the game is closed.
 */
public final class CourseTimer {
	/** How long the result stays on screen. */
	private static final long RESULT_NANOS = 6_000_000_000L;

	private final Map<String, Double> bestTimes = new HashMap<>();
	private String course;
	private boolean running;
	private long startedAt;
	private int next;
	private int total;
	private double lastTime;
	private boolean lastWasBest;
	private double lastBest;
	private long finishedAt;
	/** Whether a finished lap goes straight on into the next one. */
	private boolean endless;
	/** Whether the last lap beat a time set before it (not just the first lap on a course). */
	private boolean lastBeatRecord;
	private double lastImprovement;
	private int lap;

	/** Starts a run through a course of this many hoops, starting at a hoop with this id. */
	public void start(UUID startHoop, int hoops) {
		course = startHoop + "/" + hoops;
		running = true;
		startedAt = System.nanoTime();
		next = 1;
		total = hoops;
		finishedAt = 0;
		lap = 1;
	}

	public boolean endless() {
		return endless;
	}

	public void setEndless(boolean endless) {
		this.endless = endless;
	}

	/** Which lap of the run this is, from 1. */
	public int lap() {
		return lap;
	}

	/** Index of the hoop to fly through next: 0 once only the finish is left. */
	public int next() {
		return expectsFinish() ? 0 : next;
	}

	/** Whether all hoops are done and only the way back through the start is left. */
	public boolean expectsFinish() {
		return next >= total;
	}

	public int total() {
		return total;
	}

	/** Counts the next hoop as flown. */
	public void advance() {
		next++;
	}

	/** Ends the lap. In endless mode the next lap starts right away. */
	public void finish() {
		long now = System.nanoTime();
		lastTime = (now - startedAt) / 1e9;
		finishedAt = now;
		if (endless) {
			startedAt = now;
			next = 1;
			lap++;
		} else {
			running = false;
		}
		double best = bestTimes.getOrDefault(course, Double.POSITIVE_INFINITY);
		lastWasBest = lastTime < best;
		lastBeatRecord = lastWasBest && best != Double.POSITIVE_INFINITY;
		lastImprovement = lastBeatRecord ? best - lastTime : 0;
		lastBest = Math.min(best, lastTime);
		bestTimes.put(course, lastBest);
	}

	/** Forgets an unfinished run, when a new flight starts. */
	public void cancel() {
		running = false;
	}

	public boolean running() {
		return running;
	}

	public double seconds() {
		return (System.nanoTime() - startedAt) / 1e9;
	}

	/** Whether a finished run should still be shown. */
	public boolean showingResult() {
		return finishedAt != 0 && System.nanoTime() - finishedAt < RESULT_NANOS;
	}

	public double lastTime() {
		return lastTime;
	}

	public boolean lastWasBest() {
		return lastWasBest;
	}

	public boolean lastBeatRecord() {
		return lastBeatRecord;
	}

	/** By how many seconds the last lap beat the old record. */
	public double lastImprovement() {
		return lastImprovement;
	}

	/** Seconds since the last lap was finished, or a large number if none was. */
	public double secondsSinceFinish() {
		return finishedAt == 0 ? Double.MAX_VALUE : (System.nanoTime() - finishedAt) / 1e9;
	}

	public double bestTime() {
		return lastBest;
	}
}
