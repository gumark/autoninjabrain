package com.autoeyes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrongholdPriorTest {
	@Test
	void chunkAreaIntegrationIncludesRingBoundaryCells() {
		int inner = (int) Math.round(StrongholdRings.INNER[0]);
		int outer = (int) Math.round(StrongholdRings.OUTER[0]);
		assertTrue(StrongholdPrior.rawDensity(outer, 0) > 0);
		assertEquals(0.0, StrongholdPrior.rawDensity(outer + 1, 0));
		assertTrue(StrongholdPrior.rawDensity(outer, 0) < StrongholdPrior.rawDensity(outer - 1, 0));
		assertTrue(StrongholdPrior.rawDensity(inner, 0) > 0);
		assertEquals(0.0, StrongholdPrior.rawDensity(inner - 1, 0));
	}

	@Test
	void snappedPriorIncludesChunksBeyondTheRawOuterRadius() {
		int outer = (int) Math.round(StrongholdRings.OUTER[0]);
		assertTrue(StrongholdPrior.density(outer, 0) > 0);
		assertTrue(StrongholdPrior.density(outer + 7, 0) > 0);
		assertTrue(StrongholdPrior.density(0, outer + 7) > 0);
		assertEquals(0.0, StrongholdPrior.density(outer + 8, 0));
	}

	@Test
	void priorIsZeroInsideTheRingHoleAndBetweenRings() {
		assertEquals(0.0, StrongholdPrior.density(0, 0));
		assertEquals(0.0, StrongholdPrior.density(50, 0));
		assertEquals(0.0, StrongholdPrior.density(200, 0));
		assertEquals(0.0, StrongholdPrior.density(10000, 0));
	}

	@Test
	void rawCellMassIsSymmetricAcrossAxesAndSwappedCoordinates() {
		double mass = StrongholdPrior.rawDensity(123, 45);
		assertTrue(mass > 0);
		assertEquals(mass, StrongholdPrior.rawDensity(-123, 45), mass * 1e-12);
		assertEquals(mass, StrongholdPrior.rawDensity(123, -45), mass * 1e-12);
		assertEquals(mass, StrongholdPrior.rawDensity(-45, -123), mass * 1e-12);
		assertEquals(mass, StrongholdPrior.rawDensity(45, 123), mass * 1e-11);
		double snapped = StrongholdPrior.density(123, 45);
		assertTrue(snapped > 0);
		assertEquals(snapped, StrongholdPrior.density(45, 123), snapped * 1e-12);
	}

	@Test
	void ringZeroMassMatchesItsIntegratedStrongholdCount() {
		int limit = (int) Math.ceil(StrongholdRings.OUTER[0]) + 8;
		double sum = 0.0;
		for (int cx = -limit; cx <= limit; cx++) {
			for (int cz = -limit; cz <= limit; cz++) {
				sum += StrongholdPrior.density(cx, cz);
			}
		}
		assertEquals(StrongholdRings.COUNT[0], sum, 1e-6);
	}

	@Test
	void nearestWeightingIsOneAtThePlayersOwnChunk() {
		StrongholdPrior.NearestWeighting weighting =
				StrongholdPrior.nearestWeighting(100 * 16 + 8, 8);
		assertEquals(1.0, weighting.weight(100, 0), 1e-12);
		double near = weighting.weight(120, 0);
		double far = weighting.weight(160, 0);
		assertTrue(near > 0.0 && near < 1.0);
		assertTrue(far > 0.0 && far < near);
	}

	@Test
	void nearestWeightingRejectsCandidatesThatCannotBeNearest() {
		StrongholdPrior.NearestWeighting weighting = StrongholdPrior.nearestWeighting(0, 0);
		// Every ring-zero stronghold is much closer to the origin than this ring-one chunk.
		assertEquals(0.0, weighting.weight(300, 0));
		double innerCandidate = weighting.weight(120, 0);
		double outerCandidate = weighting.weight(160, 0);
		assertTrue(innerCandidate > 0.0);
		assertTrue(outerCandidate > 0.0 && outerCandidate < innerCandidate);
	}

	@Test
	void survivalAllowsRoundedAndSnappedOuterEdgeFromSpawn() {
		var weighting = StrongholdPrior.nearestWeighting(0, 0);
		assertTrue(weighting.weight(175, 0) > 0.0);
		assertTrue(weighting.weight(0, -175) > 0.0);
		assertEquals(StrongholdPrior.nearestWeighting(-1, -1).weight(-110, 5),
				StrongholdPrior.nearestWeighting(-0.01, -0.25).weight(-110, 5));
	}

	@Test
	void nearestWeightingRejectsNonFinitePlayerCoordinates() {
		assertThrows(IllegalArgumentException.class,
				() -> StrongholdPrior.nearestWeighting(Double.NaN, 0));
		assertThrows(IllegalArgumentException.class,
				() -> StrongholdPrior.nearestWeighting(0, Double.POSITIVE_INFINITY));
	}

	@Test
	void diskOverlapIsAccurateForASmallLensFarFromTheOrigin() {
		// Reference: numerical integration of the vertical overlap chord, refined
		// with 1,000, 4,000, 16,000 and 64,000 Simpson panels to 3041.98247.
		assertEquals(3041.9825, StrongholdPrior.overlapArea(1512.0, 1_000_000.0, 998_500.0), 0.001);
		assertEquals(Math.PI * 100.0 * 100.0, StrongholdPrior.overlapArea(100.0, 20.0, 500.0), 1e-10);
		assertEquals(0.0, StrongholdPrior.overlapArea(100.0, 250.0, 150.0), 0.0);
	}
}
