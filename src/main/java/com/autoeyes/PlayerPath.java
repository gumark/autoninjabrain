package com.autoeyes;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The player's recent positions around a throw. A local use supplies the actual
 * launch position and the eye tracker confirms ownership, so the fitted ray is only
 * anchored to a recorded position near that use, rather than to any position the
 * player happened to occupy later in the flight.
 */
final class PlayerPath {
	/** Cover the longest tracked flight plus every tick from use to first sight. */
	static final int CAPACITY = EyeTracker.MAX_TRACKED_TICKS + EyeTracker.MAX_USE_DELAY_TICKS + 1;
	/**
	 * The ray starts at the throw position itself, so only packet quantisation and
	 * the one-tick gap between a local position and the server's copy remain.
	 */
	static final double MAX_OFFSET = 0.35;
	/**
	 * Accept only positions at the captured local use, allowing for packet/client
	 * position differences at that moment. Later positions during the flight, even
	 * on the same ray, are not launch anchors.
	 */
	static final double MAX_LAUNCH_DISTANCE = 0.5;
	private final Deque<double[]> positions = new ArrayDeque<>(CAPACITY);
	private long tick;

	void record(double x, double z) {
		tick++;
		while (!positions.isEmpty() && tick - positions.getFirst()[2] >= CAPACITY) {
			positions.removeFirst();
		}
		positions.addLast(new double[]{x, z, tick});
	}

	void recordUse(double x, double z) {
		if (!positions.isEmpty() && positions.getLast()[2] == tick) {
			positions.removeLast();
		}
		positions.addLast(new double[]{x, z, tick});
	}

	/**
	 * Finds the recorded position nearest the launch/use position that the fitted
	 * ray passes within {@link #MAX_OFFSET} of and that lies within
	 * {@link #MAX_LAUNCH_DISTANCE} of the use.
	 */
	double[] findStart(LineFit fit, double launchX, double launchZ) {
		return findStart(fit, launchX, launchZ, tick);
	}

	double[] findStart(LineFit fit, double launchX, double launchZ, long useTick) {
		if (fit == null) {
			return null;
		}
		double bestDistanceSq = Double.POSITIVE_INFINITY;
		double[] best = null;
		for (double[] position : positions) {
			if (Math.abs(position[2] - useTick) > 1 || fit.distanceTo(position[0], position[1]) > MAX_OFFSET) {
				continue;
			}
			double dx = position[0] - launchX;
			double dz = position[1] - launchZ;
			double distanceSq = dx * dx + dz * dz;
			if (distanceSq > MAX_LAUNCH_DISTANCE * MAX_LAUNCH_DISTANCE) {
				continue;
			}
			if (distanceSq < bestDistanceSq) {
				bestDistanceSq = distanceSq;
				best = position;
			}
		}
		return best == null ? null : new double[]{best[0], best[1]};
	}

	void clear() {
		positions.clear();
		tick = 0;
	}
}
