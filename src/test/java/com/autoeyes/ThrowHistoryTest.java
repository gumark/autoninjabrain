package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ThrowHistoryTest {
	private static final double SIGMA = 0.002;
	private static final int RESET_DISTANCE = 1000;
	private static final int OLD_CHUNK_X = 100;
	private static final int OLD_CHUNK_Z = 0;
	private static final int NEW_CHUNK_X = 80;
	private static final int NEW_CHUNK_Z = 80;

	@Test
	void startsEmptyAndAcceptsTheFirstThrow() {
		ThrowHistory history = new ThrowHistory();
		assertNull(history.result());
		assertEquals(0, history.size());
		assertNull(history.last());

		EyeThrow first = activeFirst();
		assertEquals(ThrowHistory.Outcome.ACCEPTED, history.add(first, SIGMA, RESET_DISTANCE));
		assertEquals(1, history.size());
		assertSame(first, history.last());
		assertNotNull(history.result());
	}

	@Test
	void acceptsAConsistentThrowAndReportsTheOldTarget() {
		ThrowHistory history = new ThrowHistory();
		assertEquals(ThrowHistory.Outcome.ACCEPTED,
				history.add(activeFirst(), SIGMA, RESET_DISTANCE));
		EyeThrow second = activeSecond();
		assertEquals(ThrowHistory.Outcome.ACCEPTED, history.add(second, SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertSame(second, history.last());
		assertNotNull(history.result());
		assertEquals(OLD_CHUNK_X, history.result().best.chunkX);
		assertEquals(OLD_CHUNK_Z, history.result().best.chunkZ);
		assertTrue(history.result().best.probability > 0.9);
	}

	@Test
	void conflictingThrowKeepsAcceptedMeasurementsAndResultIntact() {
		ThrowHistory history = activeHistory();
		StrongholdSolver.Result before = history.result();
		EyeThrow second = history.last();

		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(pendingThrow(), SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertSame(second, history.last());
		assertSame(before, history.result());
		assertEquals(OLD_CHUNK_X, history.result().best.chunkX);
		assertEquals(OLD_CHUNK_Z, history.result().best.chunkZ);
	}

	@Test
	void throwFittingActiveHistoryDiscardsThePendingAnomaly() {
		ThrowHistory history = activeHistory();
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(pendingThrow(), SIGMA, RESET_DISTANCE));

		EyeThrow fitting = aimAt(100, 100, OLD_CHUNK_X, OLD_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.ACCEPTED, history.add(fitting, SIGMA, RESET_DISTANCE));
		assertEquals(3, history.size());
		assertSame(fitting, history.last());
		assertNotNull(history.result());
		assertEquals(OLD_CHUNK_X, history.result().best.chunkX);
		assertEquals(OLD_CHUNK_Z, history.result().best.chunkZ);

		// The quarantined anomaly must not remain available for a later switch.
		EyeThrow corroborating = aimAt(100, -100, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(corroborating, SIGMA, RESET_DISTANCE));
		assertEquals(3, history.size());
		assertSame(fitting, history.last());
	}

	@Test
	void corroboratingPairAfterMovementSwitchesToTheNewTarget() {
		ThrowHistory history = activeHistory();
		StrongholdSolver.Result oldResult = history.result();
		EyeThrow pending = pendingThrow();
		assertEquals(ThrowHistory.Outcome.CONFLICT, history.add(pending, SIGMA, RESET_DISTANCE));

		EyeThrow corroborating = aimAt(100, -100, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.SWITCHED,
				history.add(corroborating, SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertSame(corroborating, history.last());
		assertNotSame(oldResult, history.result());
		assertNotNull(history.result());
		assertEquals(NEW_CHUNK_X, history.result().best.chunkX);
		assertEquals(NEW_CHUNK_Z, history.result().best.chunkZ);
		assertTrue(history.result().best.probability > 0.9);

		history.undo(SIGMA);
		assertEquals(1, history.size());
		assertSame(pending, history.last());
	}

	@Test
	void stationaryDuplicateDoesNotSwitch() {
		ThrowHistory history = activeHistory();
		StrongholdSolver.Result before = history.result();
		EyeThrow acceptedLast = history.last();
		EyeThrow pending = pendingThrow();
		assertEquals(ThrowHistory.Outcome.CONFLICT, history.add(pending, SIGMA, RESET_DISTANCE));

		EyeThrow duplicate = aimAt(pending.playerX, pending.playerZ, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(duplicate, SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertSame(acceptedLast, history.last());
		assertSame(before, history.result());
		assertEquals(OLD_CHUNK_X, history.result().best.chunkX);

		EyeThrow corroborating = aimAt(100, -100, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.SWITCHED,
				history.add(corroborating, SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertSame(corroborating, history.last());
		assertEquals(NEW_CHUNK_X, history.result().best.chunkX);
		history.undo(SIGMA);
		assertSame(duplicate, history.last());
	}

	@Test
	void nonCorroboratingConflictReplacesThePendingThrow() {
		ThrowHistory history = activeHistory();
		EyeThrow firstPending = aimAt(0, 0, NEW_CHUNK_X, NEW_CHUNK_Z);
		EyeThrow secondPending = aimAt(0, 0, 0, -100);
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(firstPending, SIGMA, RESET_DISTANCE));
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(secondPending, SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertEquals(OLD_CHUNK_X, history.result().best.chunkX);

		EyeThrow corroborating = aimAt(100, -100, 0, -100);
		assertEquals(ThrowHistory.Outcome.SWITCHED,
				history.add(corroborating, SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertEquals(0, history.result().best.chunkX);
		assertEquals(-100, history.result().best.chunkZ);
		history.undo(SIGMA);
		assertSame(secondPending, history.last());
	}

	@Test
	void movementBeyondResetDistanceStartsAFreshHistoryAndDropsPending() {
		ThrowHistory history = activeHistory();
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(pendingThrow(), SIGMA, RESET_DISTANCE));

		EyeThrow far = aimAt(1000, 300, OLD_CHUNK_X, OLD_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.RESET, history.add(far, SIGMA, RESET_DISTANCE));
		assertEquals(1, history.size());
		assertSame(far, history.last());
		assertNotNull(history.result());

		// This throw is within resetDistance of far and would corroborate the old
		// pending throw, but reset discarded that pending throw.
		EyeThrow corroborating = aimAt(100, -100, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(corroborating, SIGMA, RESET_DISTANCE));
		assertEquals(1, history.size());
		assertSame(far, history.last());
	}

	@Test
	void twoConflictsOnOppositeSidesOfTheSearchMustAlsoRespectTheResetLimit() {
		ThrowHistory history = activeHistory();
		EyeThrow left = aimAt(-280, 200, NEW_CHUNK_X, NEW_CHUNK_Z);
		EyeThrow right = aimAt(-120, 200, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.CONFLICT, history.add(left, SIGMA, 100));
		assertEquals(ThrowHistory.Outcome.CONFLICT, history.add(right, SIGMA, 100));
		assertEquals(OLD_CHUNK_X, history.result().best.chunkX);
	}

	@Test
	void anImpossibleBearingCannotReplaceAPlausiblePendingThrow() {
		ThrowHistory history = new ThrowHistory();
		EyeThrow first = aimAt(100000, 0, 1500, 0);
		assertEquals(ThrowHistory.Outcome.ACCEPTED, history.add(first, SIGMA, RESET_DISTANCE));
		StrongholdSolver.Result previous = history.result();
		EyeThrow away = new EyeThrow(100000, 0, -90, 100000, 0);
		assertEquals(ThrowHistory.Outcome.INVALID, history.add(away, SIGMA, RESET_DISTANCE));
		assertSame(previous, history.result());
		assertSame(first, history.last());
	}

	@Test
	void movementEqualToResetDistanceDoesNotReset() {
		ThrowHistory history = new ThrowHistory();
		assertEquals(ThrowHistory.Outcome.ACCEPTED,
				history.add(aimAt(0, 0, OLD_CHUNK_X, OLD_CHUNK_Z), SIGMA, RESET_DISTANCE));
		EyeThrow atLimit = aimAt(RESET_DISTANCE, 0, OLD_CHUNK_X, OLD_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.ACCEPTED,
				history.add(atLimit, SIGMA, RESET_DISTANCE));
		assertEquals(2, history.size());
		assertSame(atLimit, history.last());
	}

	@Test
	void undoRemovesLastAcceptedThrowAndDropsPending() {
		ThrowHistory history = new ThrowHistory();
		EyeThrow acceptedFirst = aimAt(0, 0, OLD_CHUNK_X, OLD_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.ACCEPTED,
				history.add(acceptedFirst, SIGMA, RESET_DISTANCE));
		assertEquals(ThrowHistory.Outcome.ACCEPTED,
				history.add(aimAt(-200, 200, OLD_CHUNK_X, OLD_CHUNK_Z), SIGMA, RESET_DISTANCE));
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(pendingThrow(), SIGMA, RESET_DISTANCE));

		history.undo(SIGMA);
		assertEquals(1, history.size());
		assertSame(acceptedFirst, history.last());
		assertNotNull(history.result());

		// The pending throw was dropped, so this does not switch to a new pair.
		EyeThrow corroborating = aimAt(100, -100, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(corroborating, SIGMA, RESET_DISTANCE));
		assertEquals(1, history.size());
		assertSame(acceptedFirst, history.last());

		history.undo(SIGMA);
		assertEquals(0, history.size());
		assertNull(history.last());
		assertNull(history.result());
		history.undo(SIGMA);
		assertEquals(0, history.size());
		assertNull(history.result());
	}

	@Test
	void clearDiscardsAcceptedThrowsPendingThrowAndResult() {
		ThrowHistory history = activeHistory();
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(pendingThrow(), SIGMA, RESET_DISTANCE));

		history.clear();
		assertEquals(0, history.size());
		assertNull(history.last());
		assertNull(history.result());

		EyeThrow fresh = aimAt(0, 0, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.ACCEPTED, history.add(fresh, SIGMA, RESET_DISTANCE));
		assertEquals(1, history.size());
		assertSame(fresh, history.last());
		assertNotNull(history.result());
	}

	@Test
	void recomputeUsesTheNewBearingErrorOnAcceptedThrows() {
		ThrowHistory history = activeHistory();
		StrongholdSolver.Result before = history.result();
		EyeThrow last = history.last();
		double oldProbability = before.best.probability;

		history.recompute(0.5);
		assertNotNull(history.result());
		assertNotSame(before, history.result());
		assertNotEquals(oldProbability, history.result().best.probability);
		assertEquals(2, history.size());
		assertSame(last, history.last());

		ThrowHistory empty = new ThrowHistory();
		empty.recompute(0.05);
		assertNull(empty.result());
	}

	@Test
	void unsolvableThrowIsInvalidAndLeavesNoPollutedHistory() {
		ThrowHistory history = new ThrowHistory();
		EyeThrow unsolvable = new EyeThrow(100000, 0, -90, 100000, 0);
		assertNull(StrongholdSolver.solve(List.of(unsolvable), SIGMA));
		assertEquals(ThrowHistory.Outcome.INVALID,
				history.add(unsolvable, SIGMA, RESET_DISTANCE));
		assertEquals(0, history.size());
		assertNull(history.last());
		assertNull(history.result());

		ThrowHistory active = activeHistory();
		assertEquals(ThrowHistory.Outcome.INVALID,
				active.add(unsolvable, SIGMA, RESET_DISTANCE));
		assertEquals(0, active.size());
		assertNull(active.last());
		assertNull(active.result());
	}

	@Test
	void invalidInputsLeaveTheHistoryUnchanged() {
		ThrowHistory history = new ThrowHistory();
		assertEquals(ThrowHistory.Outcome.INVALID, history.add(null, SIGMA, RESET_DISTANCE));
		assertEquals(ThrowHistory.Outcome.INVALID,
				history.add(new EyeThrow(Double.NaN, 0, 0, 0, 0), SIGMA, RESET_DISTANCE));
		assertEquals(0, history.size());
		assertNull(history.last());
		assertNull(history.result());

		ThrowHistory seeded = activeHistory();
		StrongholdSolver.Result before = seeded.result();
		EyeThrow last = seeded.last();
		List<EyeThrow> malformed = List.of(
				new EyeThrow(Double.NaN, 0, 0, 0, 0),
				new EyeThrow(0, Double.POSITIVE_INFINITY, 0, 0, 0),
				new EyeThrow(0, 0, Double.NaN, 0, 0),
				new EyeThrow(0, 0, 0, Double.NEGATIVE_INFINITY, 0),
				new EyeThrow(0, 0, 0, 0, Double.NaN));
		for (EyeThrow bad : malformed) {
			assertEquals(ThrowHistory.Outcome.INVALID, seeded.add(bad, SIGMA, RESET_DISTANCE));
		}
		for (double badSigma : new double[]{0.0, -0.1, Double.NaN, Double.POSITIVE_INFINITY}) {
			assertEquals(ThrowHistory.Outcome.INVALID,
					seeded.add(pendingThrow(), badSigma, RESET_DISTANCE));
		}
		assertEquals(ThrowHistory.Outcome.INVALID,
				seeded.add(pendingThrow(), SIGMA, -1));
		assertEquals(2, seeded.size());
		assertSame(last, seeded.last());
		assertSame(before, seeded.result());

		assertThrows(IllegalArgumentException.class, () -> seeded.undo(0.0));
		assertThrows(IllegalArgumentException.class, () -> seeded.recompute(Double.NaN));
		assertEquals(2, seeded.size());
		assertSame(last, seeded.last());
		assertSame(before, seeded.result());
	}

	@Test
	void fullHistoryRejectsAdditionalConsistentThrowsWithoutLosingAcceptedData() {
		ThrowHistory history = new ThrowHistory();
		for (int i = 0; i < ThrowHistory.MAX_ACCEPTED; i++) {
			assertEquals(ThrowHistory.Outcome.ACCEPTED,
					history.add(aimAt(i * 0.05, 0, OLD_CHUNK_X, OLD_CHUNK_Z), SIGMA, RESET_DISTANCE));
		}
		assertEquals(ThrowHistory.MAX_ACCEPTED, history.size());
		StrongholdSolver.Result before = history.result();
		assertEquals(ThrowHistory.Outcome.FULL,
				history.add(aimAt(0, 100, OLD_CHUNK_X, OLD_CHUNK_Z), SIGMA, RESET_DISTANCE));
		assertEquals(ThrowHistory.MAX_ACCEPTED, history.size());
		assertSame(before, history.result());

		history.undo(SIGMA);
		assertEquals(ThrowHistory.MAX_ACCEPTED - 1, history.size());
		assertNotNull(history.result());
	}

	@Test
	void consistentThrowAtCapacityStillResolvesThePendingAnomaly() {
		ThrowHistory history = new ThrowHistory();
		for (int i = 0; i < ThrowHistory.MAX_ACCEPTED; i++) {
			assertEquals(ThrowHistory.Outcome.ACCEPTED,
					history.add(aimAt(i * 0.05, 0, OLD_CHUNK_X, OLD_CHUNK_Z), SIGMA, RESET_DISTANCE));
		}
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(pendingThrow(), SIGMA, RESET_DISTANCE));
		assertEquals(ThrowHistory.Outcome.FULL,
				history.add(aimAt(100, 100, OLD_CHUNK_X, OLD_CHUNK_Z), SIGMA, RESET_DISTANCE));

		EyeThrow corroborating = aimAt(100, -100, NEW_CHUNK_X, NEW_CHUNK_Z);
		assertEquals(ThrowHistory.Outcome.CONFLICT,
				history.add(corroborating, SIGMA, RESET_DISTANCE),
				"The anomaly was resolved by the consistent throw and must not seed a switch");
		assertEquals(ThrowHistory.MAX_ACCEPTED, history.size());
	}

	private static ThrowHistory activeHistory() {
		ThrowHistory history = new ThrowHistory();
		assertEquals(ThrowHistory.Outcome.ACCEPTED,
				history.add(activeFirst(), SIGMA, RESET_DISTANCE));
		assertEquals(ThrowHistory.Outcome.ACCEPTED,
				history.add(activeSecond(), SIGMA, RESET_DISTANCE));
		assertNotNull(history.result());
		assertEquals(OLD_CHUNK_X, history.result().best.chunkX);
		assertEquals(OLD_CHUNK_Z, history.result().best.chunkZ);
		return history;
	}

	private static EyeThrow activeFirst() {
		return aimAt(0, 0, OLD_CHUNK_X, OLD_CHUNK_Z);
	}

	private static EyeThrow activeSecond() {
		return aimAt(-200, 200, OLD_CHUNK_X, OLD_CHUNK_Z);
	}

	private static EyeThrow pendingThrow() {
		return aimAt(0, 0, NEW_CHUNK_X, NEW_CHUNK_Z);
	}

	private static EyeThrow aimAt(double x, double z, int chunkX, int chunkZ) {
		return new EyeThrow(x, z, Angles.bearingOf(chunkX * 16.0 - x, chunkZ * 16.0 - z), x, z);
	}
}
