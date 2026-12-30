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
		// The last recorded position lies 19 blocks east and 38 south of the first.
		double[] start = path.findStart(verticalRay(29), 29, 58);
		assertNotNull(start);
		assertEquals(29, start[0]);
		assertEquals(58, start[1]);
	}

	@Test
	void selectsTheValidPositionNearestTheLaunchPosition() {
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
	void rejectsALatePositionFarFromTheUseEvenOnTheSameRay() {
		PlayerPath path = new PlayerPath();
		// The ray passes exactly through this later position, but it is 40 blocks
		// from the local use and cannot serve as the launch anchor.
		path.record(10, 60);
		assertNull(path.findStart(verticalRay(10), 10, 20));
	}

	@Test
	void rejectsAPositionEvenSlightlyLaterThanTheUseOnTheSameRay() {
		PlayerPath path = new PlayerPath();
		// The ray passes through this position, but it is over a block from the
		// captured use position, so it is not the launch-time anchor.
		path.record(10, 21);
		assertNull(path.findStart(verticalRay(10), 11, 20));
	}

	@Test
	void anchorsMeasurementAtValidatedLaunchPositionProjectedOntoFittedRay() {
		PlayerPath path = new PlayerPath();
		path.record(9.9, 20);

		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(10, 20);
		for (int tick = 0; tick < 13; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, 10, 20 + tick);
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
		// Projecting onto the line crosses a block boundary, but the player stayed in block 9.
		assertEquals(9.9, measured.playerX, 1e-9);
		assertEquals(20, measured.playerZ, 1e-9);
		assertEquals(fit.angle, measured.angle);
		assertNull(EyeSession.anchoredThrow(fit, completed.get(0), new PlayerPath()));
	}

	@Test
	void noisyFlightThroughTheLaunchIsRejectedEvenWithManySamples() {
		PlayerPath path = new PlayerPath();
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		path.recordUse(0, 0);
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 15; tick++) {
			path.record(0, 0);
			tracker.beginTick();
			tracker.observe(id, tick * 0.8, tick % 2 == 0 ? 0.5 : -0.5);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		var flight = tracker.endTick().getFirst();
		LineFit fit = LineFit.fit(flight.samples);
		assertNotNull(fit);
		assertTrue(fit.distanceTo(0, 0) < PlayerPath.MAX_OFFSET);
		assertNull(EyeSession.anchoredThrow(fit, flight, path));
	}

	@Test
	void eyeApproachingFromBehindThePlayerIsNotAForwardThrow() {
		PlayerPath path = new PlayerPath();
		path.recordUse(0, 20);
		path.record(0, 20);
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 20);
		for (int tick = 0; tick < 6; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, 0, 18.5 + tick * 0.5);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		EyeTracker.Measurement flight = completed.get(0);
		LineFit fit = LineFit.fit(flight.samples);
		assertNotNull(fit);
		assertEquals(0.0, fit.distanceTo(0, 20), 1e-9);
		assertNull(EyeSession.anchoredThrow(fit, flight, path),
				"A reverse track that passes the player is still not a launch from the player");
	}

	@Test
	void forgetsPositionsOlderThanAnEyeFlight() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		for (int tick = 0; tick < PlayerPath.CAPACITY; tick++) {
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
		int pathTick = 0;
		path.record(0, 20);
		tracker.beginTick();
		tracker.usedEye(0, 20);
		// Wait almost the whole allowed sighting delay while the player walks away.
		for (int i = 0; i < EyeTracker.MAX_USE_DELAY_TICKS - 1; i++) {
			path.record(++pathTick, 20);
			tracker.beginTick();
			assertTrue(tracker.endTick().isEmpty());
		}
		List<EyeTracker.Measurement> maximumFlight = List.of();
		for (int tick = 0; tick < EyeTracker.MAX_TRACKED_TICKS; tick++) {
			path.record(++pathTick, 20);
			tracker.beginTick();
			tracker.observe(id, 0, 25 + tick * 0.25);
			List<EyeTracker.Measurement> completed = tracker.endTick();
			if (tick < EyeTracker.MAX_TRACKED_TICKS - 1) {
				assertTrue(completed.isEmpty());
			} else {
				assertEquals(1, completed.size());
				maximumFlight = completed;
			}
		}

		assertEquals(1, maximumFlight.size());
		EyeTracker.Measurement measurement = maximumFlight.get(0);
		LineFit fit = LineFit.fit(measurement.samples);
		assertNotNull(fit);
		double[] start = path.findStart(fit, measurement.playerX, measurement.playerZ, measurement.useTick);
		assertNotNull(start);
		assertEquals(0, start[0], 1e-9);
		assertEquals(20, start[1], 1e-9);
	}

	@Test
	void laterCrossingCloseToTheUseDoesNotValidateTheLaunch() {
		PlayerPath path = new PlayerPath();
		path.recordUse(10.45, 20);
		path.record(10.45, 20);
		path.record(10, 20);
		assertNull(path.findStart(verticalRay(10), 10.45, 20, 0));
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
