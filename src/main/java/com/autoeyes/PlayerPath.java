package com.autoeyes;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The player's recent positions. An eye of ender leaves its thrower's exact X/Z
 * and flies in a straight line towards its target, so a measured ray must pass
 * through a position this player actually stood at. A ray that misses every
 * recent position belongs to someone else.
 */
final class PlayerPath {
	/** Slightly longer than an eye's 80-tick life, so the throw position is still here. */
	private static final int CAPACITY = 110;
	/**
	 * The ray starts at the throw position itself, so only packet quantisation and
	 * the one-tick gap between a local position and the server's copy remain. A
	 * foreign ray that happens to pass this close is pointing the same way.
	 */
	static final double MAX_OFFSET = 0.35;
	private final Deque<double[]> positions = new ArrayDeque<>(CAPACITY);

	void record(double x, double z) {
		positions.addLast(new double[]{x, z});
		if (positions.size() > CAPACITY) {
			positions.removeFirst();
		}
	}

	boolean startedHere(LineFit fit) {
		for (double[] position : positions) {
			if (fit.distanceTo(position[0], position[1]) <= MAX_OFFSET) {
				return true;
			}
		}
		return false;
	}

	void clear() {
		positions.clear();
	}
}
