package com.autoeyes;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Collects full eye flights and suppresses recently handled identities independently of Minecraft. */
final class EyeTracker {
	/** Bound tracking for modified servers while covering longer-than-vanilla flights. */
	static final int MAX_TRACKED_TICKS = 128;
	static final int MAX_FINISHED_IDS = 1024;
	private final Map<UUID, Measurement> tracked = new LinkedHashMap<>();
	// Eyes we are done with. An eye can leave the client entity list and come back, and
	// it must still count as one throw. Access order keeps recent identities while
	// bounding retention for a long-running world session.
	private final Map<UUID, Boolean> finished = new LinkedHashMap<>(16, 0.75f, true);
	private final List<Measurement> completed = new ArrayList<>();

	void beginTick() {
		completed.clear();
		for (Measurement measurement : tracked.values()) {
			measurement.seen = false;
		}
	}

	void observe(UUID id, double x, double z, double playerX, double playerZ) {
		Measurement measurement = tracked.get(id);
		if (measurement == null) {
			if (finished.get(id) != null) {
				return;
			}
			measurement = new Measurement(id, playerX, playerZ);
			tracked.put(id, measurement);
		}
		boolean firstObservationThisTick = !measurement.seen;
		measurement.seen = true;
		if (firstObservationThisTick) {
			measurement.trackedTicks++;
		}
		measurement.add(x, z);
	}

	List<Measurement> endTick() {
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

	private void complete(Measurement measurement) {
		completed.add(measurement);
		rememberFinished(measurement.id);
	}

	void discardMeasurements() {
		for (Measurement measurement : tracked.values()) {
			rememberFinished(measurement.id);
		}
		tracked.clear();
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
		tracked.clear();
		finished.clear();
		completed.clear();
	}

	static final class Measurement {
		final UUID id;
		final double playerX;
		final double playerZ;
		final List<double[]> samples = new ArrayList<>();
		private boolean seen;
		private int trackedTicks;

		private Measurement(UUID id, double playerX, double playerZ) {
			this.id = id;
			this.playerX = playerX;
			this.playerZ = playerZ;
		}

		private void add(double x, double z) {
			if (samples.size() >= MAX_TRACKED_TICKS) {
				return;
			}
			if (!samples.isEmpty()) {
				double[] last = samples.get(samples.size() - 1);
				if (Math.abs(last[0] - x) < 0.004 && Math.abs(last[1] - z) < 0.004) {
					return;
				}
			}
			samples.add(new double[]{x, z});
		}
	}
}
