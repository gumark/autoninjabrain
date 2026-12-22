package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlayerPathTest {
	@Test
	void acceptsARayThroughARecentPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		assertNotNull(path.findStart(verticalRay(10), 10, 20));
	}

	@Test
	void rejectsARayThatPassesBesideEveryPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		path.record(10.5, 24);
		assertNull(path.findStart(verticalRay(12), 10, 24));
	}

	@Test
	void acceptsARayThroughAnyPositionAfterMovement() {
		PlayerPath path = new PlayerPath();
		for (int tick = 0; tick < 20; tick++) {
			path.record(10 + tick, 20 + 2.0 * tick);
		}
		// The last recorded position lies on a ray 48 blocks east and 38 north of the first.
		double[] start = path.findStart(verticalRay(29), 29, 58);
		assertNotNull(start);
		assertEquals(29, start[0]);
		assertEquals(58, start[1]);
	}

	@Test
	void estimatesLaunchFromTheValidPositionNearestFirstSeenPlayerPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		path.record(10, 24);
		path.record(10, 28);
		double[] start = path.findStart(verticalRay(10), 10, 27.5);
		assertNotNull(start);
		assertEquals(10, start[0]);
		assertEquals(28, start[1]);
	}

	@Test
	void anchorsMeasurementAtValidatedLaunchPositionProjectedOntoFittedRay() {
		PlayerPath path = new PlayerPath();
		path.record(10.3, 20);

		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		for (int tick = 0; tick < 8; tick++) {
			tracker.beginTick();
			tracker.observe(id, 10, 20 + tick * 0.5, 12, 24);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());

		LineFit fit = LineFit.fit(completed.get(0).samples);
		assertNotNull(fit);
		EyeThrow measured = EyeSession.anchoredThrow(fit, completed.get(0), path);
		assertNotNull(measured);
		assertEquals(10, measured.x, 1e-9);
		assertEquals(20, measured.z, 1e-9);
		assertEquals(10, measured.playerX, 1e-9);
		assertEquals(20, measured.playerZ, 1e-9);
		assertEquals(fit.angle, measured.angle);
		assertNull(EyeSession.anchoredThrow(fit, completed.get(0), new PlayerPath()));
	}

	@Test
	void forgetsPositionsOlderThanAnEyeFlight() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		for (int tick = 0; tick < EyeTracker.MAX_TRACKED_TICKS + 1; tick++) {
			path.record(100, 100);
		}
		assertNull(path.findStart(verticalRay(10), 10, 20));
		assertNotNull(path.findStart(verticalRay(100), 100, 100));
	}

	@Test
	void keepsLaunchPositionUntilMaximumLengthEyeFlightCompletes() {
		PlayerPath path = new PlayerPath();
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		path.record(0, 20);
		List<EyeTracker.Measurement> maximumFlight = List.of();
		for (int tick = 0; tick < EyeTracker.MAX_TRACKED_TICKS; tick++) {
			path.record(tick + 1, 20);
			tracker.beginTick();
			tracker.observe(id, 0, 20 + tick, 0, 20);
			List<EyeTracker.Measurement> completed = tracker.endTick();
			if (tick < EyeTracker.MAX_TRACKED_TICKS - 1) {
				assertTrue(completed.isEmpty());
			} else {
				assertEquals(1, completed.size());
				maximumFlight = completed;
			}
		}

		assertEquals(1, maximumFlight.size());
		LineFit fit = LineFit.fit(maximumFlight.get(0).samples);
		assertNotNull(fit);
		double[] start = path.findStart(fit, maximumFlight.get(0).playerX, maximumFlight.get(0).playerZ);
		assertNotNull(start);
		assertEquals(0, start[0]);
		assertEquals(20, start[1]);
	}

	@Test
	void clearingDropsEveryRememberedPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		path.clear();
		assertNull(path.findStart(verticalRay(10), 10, 20));
	}

	/** A due-south ray at the given X, long enough to fit. */
	private static LineFit verticalRay(double x) {
		LineFit fit = LineFit.fit(List.of(
				new double[]{x, 20},
				new double[]{x, 23},
				new double[]{x, 26},
				new double[]{x, 29}));
		assertNotNull(fit);
		return fit;
	}
}
