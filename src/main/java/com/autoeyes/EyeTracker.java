package com.autoeyes;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Collects full eye flights for eyes that can be attributed to a recent local eye
 * use, independently of Minecraft. An eye must appear soon after a local use and
 * close to the use position, and the use is consumed so a second nearby or
 * collinear eye cannot reuse it. Handled identities are remembered in a bounded
 * cache so a briefly disappearing eye is not measured twice.
 */
final class EyeTracker {
	/** Bound tracking for modified servers while covering longer-than-vanilla flights. */
	static final int MAX_TRACKED_TICKS = 128;
	static final int MAX_FINISHED_IDS = 1024;
	/** Longest delay between a local use and the first sighting of its eye. */
	static final int MAX_USE_DELAY_TICKS = 20;
	/**
	 * Base allowance for client/server position differences and spawn packet delay.
	 * Vanilla eyes travel at most about five blocks in the first twenty ticks, so
	 * this plus the per-tick allowance stays far below a foreign throw.
	 */
	static final double BASE_SPAWN_OFFSET = 2.0;
	static final double SPAWN_OFFSET_PER_DELAY_TICK = 0.25;
	/** Pending local uses retained; the oldest is dropped if the player spams uses. */
	private static final int MAX_PENDING_USES = 8;
	/** Ignore base corrections closer than this to the last retained sample. */
	private static final double MIN_SAMPLE_SEPARATION = 0.004;

	private final Map<UUID, Measurement> tracked = new LinkedHashMap<>();
	// Eyes we are done with, either measured or ignored as foreign. An eye can leave
	// the client entity list and come back, and it must still count as one throw.
	// Access order keeps recent identities while bounding retention.
	private final Map<UUID, Boolean> finished = new LinkedHashMap<>(16, 0.75f, true);
	private final List<Measurement> completed = new ArrayList<>();
	private final Map<UUID, Sighting> sightings = new LinkedHashMap<>();
	private final Deque<Use> uses = new ArrayDeque<>();
	private long tick;

	void beginTick() {
		tick++;
		completed.clear();
		pruneUses();
		for (Measurement measurement : tracked.values()) {
			measurement.seen = false;
		}
	}

	/**
	 * Records a local Ender Eye use at the player's current position. The use is
	 * available to match one eye first seen within {@link #MAX_USE_DELAY_TICKS}.
	 */
	void usedEye(double playerX, double playerZ) {
		if (!Double.isFinite(playerX) || !Double.isFinite(playerZ)) {
			return;
		}
		uses.addLast(new Use(tick, playerX, playerZ));
		while (uses.size() > MAX_PENDING_USES) {
			uses.removeFirst();
		}
	}

	void observe(UUID id, double x, double z, double playerX, double playerZ) {
		Measurement measurement = tracked.get(id);
		if (measurement != null) {
			boolean firstObservationThisTick = !measurement.seen;
			measurement.seen = true;
			if (firstObservationThisTick) {
				measurement.trackedTicks++;
			}
			measurement.add(x, z);
			return;
		}
		if (finished.get(id) != null) {
			return;
		}
		if (!Double.isFinite(x) || !Double.isFinite(z)) {
			return;
		}
		if (uses.isEmpty()) {
			rememberFinished(id);
		} else {
			sightings.putIfAbsent(id, new Sighting(id, x, z));
		}
	}

	List<Measurement> endTick() {
		matchSightings();
		Iterator<Measurement> iterator = tracked.values().iterator();
		while (iterator.hasNext()) {
			Measurement measurement = iterator.next();
			if (!measurement.seen || measurement.trackedTicks >= MAX_TRACKED_TICKS) {
				iterator.remove();
				complete(measurement);
			}
		}
		// Report only after iteration, so callbacks may safely reset the tracker.
		return completed;
	}

	/** Allowance between the use position and an eye's first observed base position. */
	static double maxSpawnOffset(long delayTicks) {
		return BASE_SPAWN_OFFSET + SPAWN_OFFSET_PER_DELAY_TICK * Math.max(0, delayTicks);
	}

	/** Compare the whole scan so a nearby player's eye cannot win just by loading first. */
	private void matchSightings() {
		while (!sightings.isEmpty() && !uses.isEmpty()) {
			Use best = null;
			Sighting closest = null;
			double bestDistance = Double.POSITIVE_INFINITY;
			for (Use use : uses) {
				double allowance = maxSpawnOffset(tick - use.tick);
				for (Sighting eye : sightings.values()) {
					double distance = Math.hypot(eye.x - use.x, eye.z - use.z);
					if (distance <= allowance && distance < bestDistance) {
						bestDistance = distance;
						closest = eye;
						best = use;
					}
				}
			}
			if (closest == null) {
				break;
			}
			uses.remove(best);
			sightings.remove(closest.id);
			Measurement measurement = new Measurement(closest.id, best.x, best.z, best.tick);
			measurement.add(closest.x, closest.z);
			measurement.seen = true;
			measurement.trackedTicks = 1;
			tracked.put(closest.id, measurement);
		}
		discardSightings();
	}

	private void discardSightings() {
		for (UUID id : sightings.keySet()) {
			rememberFinished(id);
		}
		sightings.clear();
	}

	private void pruneUses() {
		while (!uses.isEmpty() && tick - uses.peekFirst().tick > MAX_USE_DELAY_TICKS) {
			uses.removeFirst();
		}
	}

	private void complete(Measurement measurement) {
		completed.add(measurement);
		rememberFinished(measurement.id);
	}

	void discardMeasurements() {
		discardSightings();
		for (Measurement measurement : tracked.values()) {
			rememberFinished(measurement.id);
		}
		tracked.clear();
		uses.clear();
	}

	private void rememberFinished(UUID id) {
		finished.put(id, Boolean.TRUE);
		if (finished.size() > MAX_FINISHED_IDS) {
			Iterator<UUID> iterator = finished.keySet().iterator();
			iterator.next();
			iterator.remove();
		}
	}

	void clear() {
		sightings.clear();
		tracked.clear();
		finished.clear();
		completed.clear();
		uses.clear();
		tick = 0;
	}

	private record Use(long tick, double x, double z) {}

	private record Sighting(UUID id, double x, double z) {}

	static final class Measurement {
		final UUID id;
		/** Player position captured at the matched local use; the launch anchor. */
		final double playerX;
		final double playerZ;
		/** Tick of the matched local use. */
		final long useTick;
		final List<double[]> samples = new ArrayList<>();
		private boolean seen;
		private int trackedTicks;

		private Measurement(UUID id, double playerX, double playerZ, long useTick) {
			this.id = id;
			this.playerX = playerX;
			this.playerZ = playerZ;
			this.useTick = useTick;
		}

		private void add(double x, double z) {
			if (samples.size() >= MAX_TRACKED_TICKS || !Double.isFinite(x) || !Double.isFinite(z)) {
				return;
			}
			if (!samples.isEmpty()) {
				double[] last = samples.get(samples.size() - 1);
				if (Math.abs(last[0] - x) < MIN_SAMPLE_SEPARATION && Math.abs(last[1] - z) < MIN_SAMPLE_SEPARATION) {
					return;
				}
			}
			samples.add(new double[]{x, z});
		}
	}
}
