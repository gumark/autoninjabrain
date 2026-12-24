package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfirmationTest {
	@Test
	void staleConfirmationIsClearedWhenConfidenceDropsBelowThreshold() {
		Confirmation confirmation = new Confirmation();
		StrongholdSolver.Result confirmed = result(80, -40, 0.9903);
		StrongholdSolver.Result stale = result(80, -40, 0.502495);

		assertTrue(confirmation.update(confirmed, 90));
		assertFalse(confirmation.update(confirmed, 90));
		assertTrue(confirmation.arrived(80, -40));
		assertFalse(confirmation.arrived(81, -40));

		assertFalse(confirmation.update(stale, 90));
		assertFalse(confirmation.arrived(80, -40));

		assertTrue(confirmation.update(confirmed, 90));
		assertFalse(confirmation.update(confirmed, 90));
	}

	@Test
	void nullResultClearsConfirmation() {
		Confirmation confirmation = new Confirmation();
		StrongholdSolver.Result confirmed = result(80, -40, 0.9903);

		assertTrue(confirmation.update(confirmed, 90));
		assertFalse(confirmation.update(null, 90));
		assertFalse(confirmation.arrived(80, -40));
		assertTrue(confirmation.update(confirmed, 90));
	}

	@Test
	void changingTheConfirmedChunkNeedsAFreshAnnouncement() {
		Confirmation confirmation = new Confirmation();
		StrongholdSolver.Result first = result(80, -40, 0.9903);
		StrongholdSolver.Result higherOnSameChunk = result(80, -40, 0.995);
		StrongholdSolver.Result second = result(-13, 27, 0.96);

		assertTrue(confirmation.update(first, 90));
		assertFalse(confirmation.update(higherOnSameChunk, 90));
		assertTrue(confirmation.arrived(80, -40));

		assertTrue(confirmation.update(second, 90));
		assertFalse(confirmation.update(second, 90));
		assertTrue(confirmation.arrived(-13, 27));
		assertFalse(confirmation.arrived(80, -40));

		assertTrue(confirmation.update(first, 90));
		assertFalse(confirmation.arrived(-13, 27));
		assertTrue(confirmation.arrived(80, -40));
	}

	@Test
	void resetAndUndoRequireAFreshAnnouncement() {
		Confirmation confirmation = new Confirmation();
		StrongholdSolver.Result confirmed = result(80, -40, 0.9903);
		StrongholdSolver.Result stale = result(80, -40, 0.502495);

		assertTrue(confirmation.update(confirmed, 90));
		confirmation.clear();
		assertFalse(confirmation.arrived(80, -40));
		assertTrue(confirmation.update(confirmed, 90));

		// Undoing back to a weaker result clears the old confirmation.
		assertFalse(confirmation.update(stale, 90));
		assertFalse(confirmation.arrived(80, -40));
		assertTrue(confirmation.update(confirmed, 90));
	}

	@Test
	void editingTheThresholdRecomputesConfirmation() {
		Confirmation confirmation = new Confirmation();
		StrongholdSolver.Result confirmed = result(80, -40, 0.9903);
		StrongholdSolver.Result half = result(5, 5, 0.5);

		assertTrue(confirmation.update(confirmed, 90));
		assertFalse(confirmation.update(confirmed, 100));
		assertFalse(confirmation.arrived(80, -40));
		assertTrue(confirmation.update(confirmed, 99));
		assertFalse(confirmation.update(confirmed, 99));
		assertFalse(confirmation.update(confirmed, 100));

		assertTrue(confirmation.update(half, 50));
		assertFalse(confirmation.update(half, 50));
		assertFalse(confirmation.update(half, 51));
		assertFalse(confirmation.arrived(5, 5));
		assertTrue(confirmation.update(half, 50));
	}

	@Test
	void arrivalOnlyMatchesAConfirmedChunk() {
		Confirmation confirmation = new Confirmation();
		assertFalse(confirmation.arrived(80, -40));

		assertTrue(confirmation.update(result(80, -40, 0.9903), 90));
		assertTrue(confirmation.arrived(80, -40));
		assertFalse(confirmation.arrived(79, -40));
		assertFalse(confirmation.arrived(80, -39));
		assertFalse(confirmation.arrived(-80, 40));

		assertTrue(confirmation.update(result(-3, -7, 0.96), 90));
		assertFalse(confirmation.arrived(80, -40));
		assertTrue(confirmation.arrived(-3, -7));

		confirmation.clear();
		assertFalse(confirmation.arrived(-3, -7));

		assertFalse(confirmation.update(result(5, 5, 0.85), 90));
		assertFalse(confirmation.arrived(5, 5));
	}

	private static StrongholdSolver.Result result(int chunkX, int chunkZ, double probability) {
		return new StrongholdSolver.Result(
				List.of(new StrongholdSolver.Candidate(chunkX, chunkZ, probability)));
	}
}
