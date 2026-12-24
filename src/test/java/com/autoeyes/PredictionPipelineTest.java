package com.autoeyes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PredictionPipelineTest {
	@Test
	void thirdBearingCanRevokeArrivalAndUndoRestoresIt() {
		ThrowHistory history = new ThrowHistory();
		Confirmation confirmation = new Confirmation();
		double sigma = 0.05;
		history.add(aim(0, 0, 100, 0), sigma, 1000);
		history.add(aim(0, 500, 100, 0), sigma, 1000);
		assertTrue(confirmation.update(history.result(), 90));
		assertTrue(confirmation.arrived(100, 0));

		// Both adjacent chunks remain plausible when the new bearing favors the neighbor.
		assertEquals(ThrowHistory.Outcome.ACCEPTED, history.add(aim(0, 500, 101, 0), sigma, 1000));
		assertFalse(confirmation.update(history.result(), 90));
		assertFalse(confirmation.arrived(100, 0));
		assertFalse(confirmation.arrived(101, 0));

		history.undo(sigma);
		assertTrue(confirmation.update(history.result(), 90));
		assertTrue(confirmation.arrived(100, 0));
	}

	@Test
	void followingAdviceWithMinimumResetDistanceRetainsBothThrows() {
		ThrowHistory history = new ThrowHistory();
		int limit = EyeConfig.MIN_RESET_DISTANCE;
		double sigma = EyeConfig.DEFAULT_STANDARD_DEVIATION;
		EyeThrow first = aim(-0.25, -0.25, -80, -80);
		history.add(first, sigma, limit);
		StrongholdSolver.Result result = history.result();
		assertNotNull(result);
		assertTrue(result.guidance.size() > result.candidates.size());
		ThrowGuidance move = ThrowGuidance.suggest(first, result.guidance, sigma, limit);
		assertNotNull(move);
		EyeThrow second = aim(move.x() + 0.5, move.z() + 0.5, -80, -80);
		assertEquals(ThrowHistory.Outcome.ACCEPTED, history.add(second, sigma, limit));
		assertEquals(2, history.size());
		assertEquals(-80, history.result().best.chunkX);
		assertEquals(-80, history.result().best.chunkZ);
	}

	private static EyeThrow aim(double x, double z, int cx, int cz) {
		return new EyeThrow(x, z, Angles.bearingOf(cx * 16.0 - x, cz * 16.0 - z), x, z);
	}
}
