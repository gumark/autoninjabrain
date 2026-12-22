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
		for (int tick = 0; tick < 30; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick, 0, 10, 20);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> results = tracker.endTick();
		assertEquals(1, results.size());
		assertEquals(30, results.get(0).samples.size());
		assertEquals(id, results.get(0).id);
		assertEquals(10, results.get(0).playerX);
		assertEquals(29, LineFit.fit(results.get(0).samples).baseline, 1e-9);
	}

	@Test
	void capsTrackingForAnEyeThatOutlivesVanilla() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		List<EyeTracker.Measurement> maximumFlight = List.of();
		for (int tick = 0; tick < EyeTracker.MAX_TRACKED_TICKS * 2; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick, 0, 0, 0);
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
		for (int tick = 0; tick < 10; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick, 0, 0, 0);
			assertTrue(tracker.endTick().isEmpty());
			if (tick == 2) {
				tracker.discardMeasurements();
			}
		}
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
	}

	@Test
	void disappearanceReportsAllMeasurementsBeforeResetCallbacks() {
		EyeTracker tracker = new EyeTracker();
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		for (int tick = 0; tick < 6; tick++) {
			tracker.beginTick();
			tracker.observe(first, tick * 0.5, 0, 0, 0);
			tracker.observe(second, 0, tick * 0.5, 0, 0);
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
		for (int tick = 0; tick < 10; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick < 5 ? 0 : 4, 0, 0, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		List<EyeTracker.Measurement> measurements = tracker.endTick();
		assertEquals(1, measurements.size());
		assertEquals(2, measurements.get(0).samples.size());
	}

	@Test
	void anEyeThatReappearsIsMeasuredOnce() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		for (int tick = 0; tick < 6; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick * 0.1, 0, 0, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertEquals(1, tracker.endTick().size());
		// The eye comes back with enough movement for a second measurement, but its
		// finished identity suppresses that duplicate for the rest of the session,
		// until the bounded recent-identity cache evicts it.
		for (int tick = 6; tick < 6 + EyeTracker.MAX_TRACKED_TICKS; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick, 0, 0, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
	}

	@Test
	void anEyeDiscardedByResetIsNotMeasuredAfterItReappears() {
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		tracker.beginTick();
		tracker.observe(id, 0, 0, 0, 0);
		tracker.discardMeasurements();
		assertTrue(tracker.endTick().isEmpty());
		tracker.beginTick();
		assertTrue(tracker.endTick().isEmpty());
		for (int tick = 0; tick < 8; tick++) {
			tracker.beginTick();
			tracker.observe(id, tick, 0, 0, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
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
		for (int tick = 0; tick < 10; tick++) {
			tracker.beginTick();
			tracker.observe(oldest, tick, 0, 0, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
		tracker.beginTick();
		assertEquals(1, tracker.endTick().size());

		// The newest remembered identity remains suppressed during the same session.
		for (int tick = 0; tick < EyeTracker.MAX_TRACKED_TICKS; tick++) {
			tracker.beginTick();
			tracker.observe(newest, tick, 0, 0, 0);
			assertTrue(tracker.endTick().isEmpty());
		}
	}

	@Test
	void aDistantEyeIsStillMeasuredAndKeepsThePlayerPositionAtFirstSight() {
		// The session decides whose eye it is: a late first sight must not be dropped
		// without a word, and the throw point is the player position when first seen.
		EyeTracker tracker = new EyeTracker();
		UUID id = UUID.randomUUID();
		List<EyeTracker.Measurement> measurements = List.of();
		for (int tick = 0; tick < 9; tick++) {
			tracker.beginTick();
			tracker.observe(id, 40 + tick, 40, 100, 100);
			measurements = tracker.endTick();
			assertTrue(measurements.isEmpty());
		}
		tracker.beginTick();
		measurements = tracker.endTick();
		assertEquals(1, measurements.size());
		assertEquals(100, measurements.get(0).playerX);
		assertEquals(100, measurements.get(0).playerZ);
	}

	/** Treats an eye as already handled, the way a reset discards a tracked eye. */
	private static void remember(EyeTracker tracker, UUID id) {
		tracker.beginTick();
		tracker.observe(id, 0, 0, 0, 0);
		tracker.discardMeasurements();
		tracker.endTick();
	}
}
