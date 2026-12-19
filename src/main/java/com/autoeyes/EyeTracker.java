package com.autoeyes;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Collects eye samples and suppresses recently handled identities independently of Minecraft. */
final class EyeTracker {
	/**
	 * The eye flies a fixed bearing, so a long baseline is what makes the fitted
	 * direction reliable. Six early samples span barely a block; most of the
	 * flight is thrown away. An eye that never covers this much before it
	 * disappears (a stronghold closer than this) is still measured on removal.
	 */
	private static final double MIN_BASELINE = 8.0;
	private static final int MIN_SAMPLES = 6;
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
		measurement.seen = true;
		if (measurement.done) {
			return;
		}
		measurement.add(x, z);
		if (measurement.samples.size() >= MIN_SAMPLES && measurement.baseline() >= MIN_BASELINE) {
			complete(measurement);
		}
	}

	List<Measurement> endTick() {
		Iterator<Measurement> iterator = tracked.values().iterator();
		while (iterator.hasNext()) {
			Measurement measurement = iterator.next();
			if (!measurement.seen) {
				iterator.remove();
				complete(measurement);
			}
		}
		// Report only after iteration, so callbacks may safely reset the tracker.
		return completed;
	}

	private void complete(Measurement measurement) {
		if (!measurement.done) {
			measurement.done = true;
			completed.add(measurement);
		}
		rememberFinished(measurement.id);
	}

	void discardMeasurements() {
		for (Measurement measurement : tracked.values()) {
			measurement.done = true;
			measurement.samples.clear();
			rememberFinished(measurement.id);
		}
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
		private boolean done;

		private Measurement(UUID id, double playerX, double playerZ) {
			this.id = id;
			this.playerX = playerX;
			this.playerZ = playerZ;
		}

		private void add(double x, double z) {
			if (!samples.isEmpty()) {
				double[] last = samples.get(samples.size() - 1);
				if (Math.abs(last[0] - x) < 0.004 && Math.abs(last[1] - z) < 0.004) {
					return;
				}
			}
			samples.add(new double[]{x, z});
		}

		private double baseline() {
			if (samples.size() < 2) {
				return 0;
			}
			double[] first = samples.get(0);
			double[] last = samples.get(samples.size() - 1);
			return Math.hypot(last[0] - first[0], last[1] - first[1]);
		}
	}
}
