package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EyeTrackerTest {
	@Test
	void collectsTheWholeFlightBeforeReportingAnEye() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(10, 20);
		for (int tick = 0; tick < 30; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, 10 + tick, 20);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> results = tracker.endTick();
		assertEquals(1, results.size());
		EyeTracker.Measurement result = results.get(0);
		assertEquals(id, result.id);
		assertEquals(10, result.playerX);
		assertEquals(20, result.playerZ);
		assertEquals(30, result.samples.size());
		LineFit fit = LineFit.fit(result.samples);
		assertNotNull(fit);
		assertEquals(29, fit.baseline, 1e-9);
	}

	@Test
	void delayedFirstSightNearTheUseKeepsTheCapturedUsePosition() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(10, 20);
		for (int i = 0; i < 5; i++) {
			tracker.beginTick();
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		tracker.observe(id, 10.8, 20.2);
		assertTrue(tracker.endTick().isEmpty());
		for (int tick = 1; tick < 8; tick++) {
			tracker.beginTick();
			tracker.observe(id, 10.8 + tick * 0.5, 20.2);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		EyeTracker.Measurement measurement = completed.get(0);
		assertEquals(10, measurement.playerX);
		assertEquals(20, measurement.playerZ);
		assertEquals(8, measurement.samples.size());
	}

	@Test
	void useCapturedBeforeTheTickStartsStillMatchesOnTheNextTick() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		for (int i = 0; i < 3; i++) {
			tracker.beginTick();
			assertTrue(tracker.endTick().isEmpty());
		}
		// The client use callback runs during the client tick, before the end-of-tick scan.
		tracker.usedEye(10, 20);
		tracker.beginTick();
		tracker.observe(id, 10.25, 20.1);
		assertTrue(tracker.endTick().isEmpty());
		for (int tick = 1; tick < 6; tick++) {
			tracker.beginTick();
			tracker.observe(id, 10.25 + tick * 0.4, 20.1);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(10, completed.get(0).playerX);
		assertEquals(20, completed.get(0).playerZ);
	}

	@Test
	void capsTrackingForAnEyeThatOutlivesVanilla() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		List<EyeTracker.Measurement> maximumFlight = List.of();
		for (int tick = 0; tick < EyeTracker.MAX_TRACKED_TICKS * 2; tick++) {
			tracker.beginTick();
			if (tick == 0) {
				tracker.usedEye(0, 0);
			}
			tracker.observe(id, tick * 0.5, 0);
			List<EyeTracker.Measurement> completed = tracker.endTick();
			if (tick < EyeTracker.MAX_TRACKED_TICKS - 1) {
				assertTrue(completed.isEmpty());
			} else if (tick == EyeTracker.MAX_TRACKED_TICKS - 1) {
				assertEquals(1, completed.size());
				assertEquals(EyeTracker.MAX_TRACKED_TICKS, completed.get(0).samples.size());
				maximumFlight = List.copyOf(completed);
			} else {
				assertTrue(completed.isEmpty());
			}
		}
		assertEquals(1, maximumFlight.size());
	}

	@Test
	void resetDoesNotReacquireAnEyeStillInFlight() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 10; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, tick, 0);
			if (tick == 2) {
				tracker.discardMeasurements();
			}
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
	}

	@Test
	void resetClearsPendingUsesSoAnEyeAfterResetIsIgnored() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		assertTrue(tracker.endTick().isEmpty());
		tracker.discardMeasurements();
		tracker.beginTick();
		tracker.observe(id, 0.1, 0);
		assertTrue(tracker.endTick().isEmpty());
		for (int tick = 1; tick < 10; tick++) {
			tracker.beginTick();
			tracker.observe(id, 0.1 + tick * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
	}

	@Test
	void disappearanceReportsAllMeasurementsBeforeResetCallbacks() {
		EyeTracker tracker = new EyeTracker();
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 6; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(first, tick * 0.5, 0);
			tracker.observe(second, 0, tick * 0.5);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> measurements = tracker.endTick();
		assertEquals(2, measurements.size());
		for (EyeTracker.Measurement measurement : measurements) {
			assertNotNull(LineFit.fit(measurement.samples));
			tracker.discardMeasurements();
		}
	}

	@Test
	void repeatedPositionsDoNotCountAsDistinctSamples() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 10; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, tick < 5 ? 0 : 4, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> measurements = tracker.endTick();
		assertEquals(1, measurements.size());
		assertEquals(2, measurements.get(0).samples.size());
	}

	@Test
	void diagonalSpacingUsesEuclideanDistance() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		tracker.observe(id, 0, 0);
		assertTrue(tracker.endTick().isEmpty());
		tracker.beginTick();
		tracker.observe(id, 0.003, 0.003);
		assertTrue(tracker.endTick().isEmpty());
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(2, completed.get(0).samples.size());
	}

	@Test
	void keepsTrackingUntilDisappearanceAcrossRepeatedBasePositions() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		double[] corrections = {0, 0.2, 0.6, 1.3, 2.2, 3.2};
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 24; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, corrections[Math.min(tick / 4, corrections.length - 1)], 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(corrections.length, completed.get(0).samples.size());
		assertNotNull(LineFit.fit(completed.get(0).samples));
	}

	@Test
	void anEyeThatReappearsIsMeasuredOnce() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 6; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, tick * 0.1, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertEquals(1, tracker.endTick().size());
		// The eye comes back with a fresh local use and enough movement for a second
		// measurement, but its finished identity suppresses that duplicate until the
		// bounded recent-identity cache evicts it.
		tracker.usedEye(0, 0);
		for (int tick = 6; tick < 6 + EyeTracker.MAX_TRACKED_TICKS; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick * 0.1, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
	}

	@Test
	void anEyeDiscardedByResetIsNotMeasuredAfterItReappears() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		tracker.observe(id, 0, 0);
		tracker.discardMeasurements();
		assertTrue(tracker.endTick().isEmpty());
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 10; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick * 0.1, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
	}

	@Test
	void finishedEyeIdentityCacheIsBoundedAndKeepsTheMostRecentEyes() {
		EyeTracker tracker = new EyeTracker();
		UUID oldest = UUID.randomUUID();
		remember(tracker, oldest);
		UUID newest = null;
		for (int i = 0; i < EyeTracker.MAX_FINISHED_IDS; i++) {
			newest = UUID.randomUUID();
			remember(tracker, newest);
		}

		// The oldest identity has left the bounded cache and can be tracked again.
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 10; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(oldest, tick * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(oldest, completed.get(0).id);

		// The newest remembered identity remains suppressed even with a fresh use.
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < EyeTracker.MAX_TRACKED_TICKS; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(newest, tick * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
	}

	@Test
	void foreignEyeFortyEightBlocksAwayIsIgnoredEvenWhenCollinearWithThePlayer() {
		EyeTracker tracker = new EyeTracker();
		UUID foreign = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 80; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			// The eye flies along the line through the local player at (0, 0), but it
			// started 48 blocks away and cannot have been spawned by this local use.
			int correction = tick / 4;
			tracker.observe(foreign, 48.0 - correction * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
	}

	@Test
	void rejectedForeignEyeDoesNotConsumeTheLocalUse() {
		EyeTracker tracker = new EyeTracker();
		UUID foreign = UUID.randomUUID();
		UUID local = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(10, 20);
		tracker.observe(foreign, 58, 20);
		tracker.observe(local, 10.2, 20.1);
		assertTrue(tracker.endTick().isEmpty());
		for (int tick = 1; tick < 8; tick++) {
			tracker.beginTick();
			tracker.observe(foreign, 58 - tick * 0.5, 20);
			tracker.observe(local, 10.2 + tick * 0.5, 20.1);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(local, completed.get(0).id);
	}

	@Test
	void eyeVisibleBeforeTheUseCannotBeClaimedByALaterUse() {
		EyeTracker tracker = new EyeTracker();
		UUID foreign = UUID.randomUUID();
		for (int tick = 0; tick < 3; tick++) {
			tracker.beginTick();
			tracker.observe(foreign, tick * 0.2, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		for (int tick = 3; tick < 10; tick++) {
			tracker.beginTick();
			if (tick == 3) {
				tracker.usedEye(0, 0);
			}
			tracker.observe(foreign, 0.4 + (tick - 3) * 0.2, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());

		// A fresh local use and eye still work after the foreign eye was ignored.
		tracker.beginTick();
		tracker.usedEye(5, 5);
		UUID local = UUID.randomUUID();
		for (int tick = 0; tick < 8; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(local, 5 + tick * 0.5, 5);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(local, completed.get(0).id);
		assertEquals(5, completed.get(0).playerX);
		assertEquals(5, completed.get(0).playerZ);
	}

	@Test
	void oneLocalUseTracksOnlyOneNearbyEye() {
		EyeTracker tracker = new EyeTracker();
		UUID real = UUID.randomUUID();
		UUID extra = UUID.randomUUID();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int tick = 0; tick < 8; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(extra, 0.2 + tick * 0.5, 0.2);
			tracker.observe(real, tick * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(real, completed.get(0).id);
	}

	@Test
	void pendingUseExpiresAfterTheBoundedDelay() {
		EyeTracker tracker = new EyeTracker();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int i = 0; i < EyeTracker.MAX_USE_DELAY_TICKS; i++) {
			tracker.beginTick();
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		UUID id = UUID.randomUUID();
		tracker.observe(id, 0, 0);
		assertTrue(tracker.endTick().isEmpty());
		for (int tick = 1; tick < 10; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
	}

	@Test
	void firstSightAtTheMaximumDelayStillMatchesWhenCloseEnough() {
		EyeTracker tracker = new EyeTracker();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		for (int i = 0; i < EyeTracker.MAX_USE_DELAY_TICKS - 1; i++) {
			tracker.beginTick();
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		UUID id = UUID.randomUUID();
		// Five blocks matches the early vanilla drift across a maximum-length delay.
		tracker.observe(id, 5.0, 0);
		assertTrue(tracker.endTick().isEmpty());
		for (int tick = 1; tick < 12; tick++) {
			tracker.beginTick();
			tracker.observe(id, 5.0 + tick * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> completed = tracker.endTick();
		assertEquals(1, completed.size());
		assertEquals(0, completed.get(0).playerX);
		assertEquals(0, completed.get(0).playerZ);
	}

	@Test
	void eyeFirstSeenOutsideTheEarlySpawnRangeIsIgnored() {
		EyeTracker tracker = new EyeTracker();
		tracker.beginTick();
		tracker.usedEye(0, 0);
		UUID id = UUID.randomUUID();
		for (int tick = 0; tick < 10; tick++) {
			if (tick > 0) {
				tracker.beginTick();
			}
			tracker.observe(id, 2.5 + tick * 0.5, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
	}

	/** Treats an eye as already handled, the way a reset discards a tracked eye. */
	private static void remember(EyeTracker tracker, UUID id) {
		tracker.beginTick();
		tracker.usedEye(0, 0);
		tracker.observe(id, 0, 0);
		tracker.discardMeasurements();
		tracker.endTick();
	}
}
