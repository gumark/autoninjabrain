package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StrongholdSolverTest {
	@Test
	void emptyMeasurementsHaveNoPrediction() {
		assertNull(StrongholdSolver.solve(List.of(), 0.05));
	}

	@Test
	void rejectsInvalidBearingErrorAndCoordinates() {
		List<EyeThrow> throwsList = List.of(aimAt(0, 0, 100, 0));
		for (double sigma : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
			assertThrows(IllegalArgumentException.class, () -> StrongholdSolver.solve(throwsList, sigma));
		}
		assertThrows(IllegalArgumentException.class, () -> StrongholdSolver.solve(
				List.of(new EyeThrow(Double.NaN, 0, 0, 0, 0)), 0.05));
		assertThrows(IllegalArgumentException.class, () -> new EyeThrow(0, 0, 0, 0, 0, -1));
	}

	@Test
	void intersectingRaysIdentifyTheTargetChunkInEachQuadrant() {
		for (int signX : new int[]{-1, 1}) {
			for (int signZ : new int[]{-1, 1}) {
				int cx = 80 * signX;
				int cz = 80 * signZ;
				StrongholdSolver.Result result = StrongholdSolver.solve(List.of(
						aimAt(0, 0, cx, cz), aimAt(-200 * signX, 200 * signZ, cx, cz)), 0.002);
				assertNotNull(result);
				assertEquals(cx, result.best.chunkX);
				assertEquals(cz, result.best.chunkZ);
				assertTrue(result.best.probability > 0.99);
				assertEquals(cx * 16 + 4, result.best.x());
				assertEquals(cz * 16 + 4, result.best.z());
			}
		}
	}

	@Test
	void searchesStrongholdRingsWhenThePlayerIsFarOutsideThem() {
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(
				aimAt(100000, 0, 1500, 0), aimAt(100000, 30000, 1500, 0)), 0.002);
		assertNotNull(result);
		assertTrue(result.best.chunkX > 1400);
		assertTrue(Double.isFinite(result.best.probability));
	}

	@Test
	void probabilitiesStayNormalizedBeforeTheDisplayListIsTrimmed() {
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(aimAt(0, 0, 100, 0)), 0.05);
		assertNotNull(result);
		assertEquals(3, result.candidates.size());
		double sum = 0;
		double previous = 1;
		for (StrongholdSolver.Candidate candidate : result.candidates) {
			assertTrue(candidate.probability > 0 && candidate.probability <= previous);
			previous = candidate.probability;
			sum += candidate.probability;
		}
		assertTrue(sum < 1);
		assertNotNull(result.guidance);
		assertFalse(result.guidance.isEmpty());
		assertTrue(result.guidance.size() <= 24);
		Set<Long> seen = new HashSet<>();
		double guidanceSum = 0;
		double last = Double.POSITIVE_INFINITY;
		for (StrongholdSolver.Candidate candidate : result.guidance) {
			assertTrue(candidate.probability > 0 && candidate.probability <= last);
			assertTrue(candidate.probability <= 1);
			last = candidate.probability;
			guidanceSum += candidate.probability;
			assertTrue(seen.add(((long) candidate.chunkX << 32) ^ (candidate.chunkZ & 0xFFFFFFFFL)),
					"Each feasible chunk must be scored once");
		}
		assertTrue(guidanceSum <= 1.0000001);
		assertEquals(result.candidates.get(0).chunkX, result.guidance.get(0).chunkX);
		assertEquals(result.candidates.get(0).chunkZ, result.guidance.get(0).chunkZ);
	}

	@Test
	void nearestStrongholdChunkIsEnumeratedEverywhere() {
		List<int[]> chunks = strongholdChunks();
		double[][] players = {{0, 0}, {500, -300}, {1500, 1500}, {-2400, 800}, {4000, -4000},
				{12000, 6000}, {-100000, 50000}};
		for (double[] player : players) {
			int[] target = nearest(chunks, player[0], player[1]);
			StrongholdSolver.Result result = StrongholdSolver.solve(
					List.of(throwAt(player[0], player[1], target[0], target[1])), 0.0005);
			assertNotNull(result, "Nearest stronghold must be found at " + player[0] + ", " + player[1]);
			boolean found = false;
			for (StrongholdSolver.Candidate candidate : result.guidance) {
				if (candidate.chunkX == target[0] && candidate.chunkZ == target[1]) {
					found = true;
					break;
				}
			}
			assertTrue(found, "Enumeration must keep the nearest stronghold chunk " + target[0] + ", "
					+ target[1] + " at " + player[0] + ", " + player[1]);
		}
	}

	@Test
	void rejectsBearingsThatNoStrongholdCanFit() {
		assertNull(StrongholdSolver.solve(List.of(
				new EyeThrow(0, 10, 0, 0, 0),
				new EyeThrow(-Math.sin(Math.toRadians(1.0)) * 10, Math.cos(Math.toRadians(1.0)) * 10,
						1.0, 0, 0)), 0.05));
	}

	@Test
	void everyPredictionFitsAllBearings() {
		Random random = new Random(2024);
		List<int[]> chunks = strongholdChunks();
		for (int trial = 0; trial < 50; trial++) {
			double px = random.nextDouble() * 2000 - 1000;
			double pz = random.nextDouble() * 2000 - 1000;
			int[] target = nearest(chunks, px, pz);
			List<EyeThrow> throwsList = new ArrayList<>();
			for (int i = 0; i < 3; i++) {
				double ox = px + i * 60;
				double oz = pz - i * 40;
				double angle = Angles.bearingOf(target[0] * 16.0 - ox, target[1] * 16.0 - oz)
						+ random.nextGaussian() * EyeConfig.DEFAULT_STANDARD_DEVIATION;
				throwsList.add(new EyeThrow(ox - Math.sin(Math.toRadians(angle)) * 10,
						oz + Math.cos(Math.toRadians(angle)) * 10, angle, ox, oz));
			}
			StrongholdSolver.Result result = StrongholdSolver.solve(throwsList, 0.05);
			assertNotNull(result);
			assertFitsAll(result, throwsList, 0.05);
		}
	}

	@Test
	void aSingleThrowNeverReachesTheDefaultThreshold() {
		Random random = new Random(77);
		List<int[]> chunks = strongholdChunks();
		for (int trial = 0; trial < 200; trial++) {
			double radius = random.nextDouble() * 3000;
			double angle = random.nextDouble() * Math.PI * 2;
			double px = Math.cos(angle) * radius;
			double pz = Math.sin(angle) * radius;
			int[] target = nearest(chunks, px, pz);
			StrongholdSolver.Result result = StrongholdSolver.solve(
					List.of(throwAt(px, pz, target[0], target[1])), 0.05);
			assertNotNull(result);
			assertTrue(result.best.probability < EyeConfig.DEFAULT_CONFIDENCE / 100.0,
					"One bearing must not look like a final answer: " + result.best.probability);
		}
	}

	@Test
	void perThrowEffectiveSigmaAppliesToTheFiveSigmaGateAndLikelihood() {
		int targetX = 100;
		int targetZ = 20;
		EyeThrow first = new EyeThrow(0, 0,
				Angles.bearingOf(targetX * 16.0, targetZ * 16.0) + 0.15, 0, 0, 0.05);
		EyeThrow second = new EyeThrow(500, -300,
				Angles.bearingOf(targetX * 16.0 - 500, targetZ * 16.0 + 300) + 0.12, 500, -300, 0.05);
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(first, second), 0.01);
		assertNotNull(result, "Minimum measurement error must widen the five-sigma gate");
		assertFitsAll(result, List.of(first, second), 0.01);
		assertTrue(result.guidance.size() > 1);
		for (StrongholdSolver.Candidate candidate : result.guidance) {
			assertTrue(Math.abs(Angles.difference(Angles.bearingOf(
					candidate.chunkX * 16.0 - first.x, candidate.chunkZ * 16.0 - first.z), first.angle))
					<= 5.0 * first.sigma(0.01) + 1e-9);
			assertTrue(Math.abs(Angles.difference(Angles.bearingOf(
					candidate.chunkX * 16.0 - second.x, candidate.chunkZ * 16.0 - second.z), second.angle))
					<= 5.0 * second.sigma(0.01) + 1e-9);
		}
	}

	@Test
	void broadConeAtWorldBorderTerminatesAndNormalizesWithinTheRings() {
		double playerX = 29999000;
		double playerZ = 0;
		EyeThrow eyeThrow = aimAt(playerX, playerZ, 1500, 0);
		StrongholdSolver.Result result = assertTimeoutPreemptively(Duration.ofSeconds(20),
				() -> StrongholdSolver.solve(List.of(eyeThrow), 1.0));
		assertNotNull(result);
		assertFitsAll(result, List.of(eyeThrow), 1.0);
		double sum = 0;
		for (StrongholdSolver.Candidate candidate : result.candidates) {
			sum += candidate.probability;
		}
		assertTrue(sum > 0 && sum <= 1.0000001);
		assertTrue(result.guidance.size() > 1 && result.guidance.size() <= 24);
	}

	@Test
	void coneThatCrossesARingIsFoundEvenWhenItsCenterlineMisses() {
		// The centre line passes 34,899 blocks from spawn, but due west is only two degrees off.
		EyeThrow eyeThrow = new EyeThrow(1000000, 0, 92, 1000000, 0);
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(eyeThrow), 1.0);
		assertNotNull(result);
		assertFitsAll(result, List.of(eyeThrow), 1.0);
	}

	@Test
	void plausibleRunnerUpSurvivesWhenTheFormerLeaderFailsOneBearing() {
		EyeThrow last = new EyeThrow(0, 500, aimAt(0, 500, 100, 0).angle + 0.251, 0, 500);
		var throwsList = List.of(aimAt(0, 0, 100, 0), aimAt(0, 560, 100, 0),
				aimAt(0, 600, 100, 0), last);
		var result = StrongholdSolver.solve(throwsList, 0.05);
		assertNotNull(result);
		assertEquals(101, result.best.chunkX);
		assertEquals(0, result.best.chunkZ);
		assertFitsAll(result, throwsList, 0.05);
	}

	@Test
	void exactBearingsCanFindTheOutermostRoundedAndSnappedChunk() {
		var result = StrongholdSolver.solve(List.of(aimAt(2700, 0, 175, 0), aimAt(2800, 100, 175, 0)), 0.05);
		assertNotNull(result);
		assertEquals(175, result.best.chunkX);
		assertEquals(0, result.best.chunkZ);
	}

	@Test
	void chunksOutsideFiveSigmaAreNotScoredOrGuided() {
		EyeThrow eyeThrow = aimAt(0, 0, 100, 20);
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(eyeThrow), 0.05);
		assertNotNull(result);
		for (StrongholdSolver.Candidate candidate : result.guidance) {
			double error = Math.abs(Angles.difference(Angles.bearingOf(
					candidate.chunkX * 16.0 - eyeThrow.x, candidate.chunkZ * 16.0 - eyeThrow.z),
					eyeThrow.angle));
			assertTrue(error <= 0.25 + 1e-9, "Guidance included a chunk " + error + " degrees off");
		}
	}

	@Test
	void identicalRaysDoNotDoubleCountTheSameObservation() {
		EyeThrow ray = aimAt(0, 0, 100, 0);
		StrongholdSolver.Result once = StrongholdSolver.solve(List.of(ray), 0.05);
		StrongholdSolver.Result repeated = StrongholdSolver.solve(List.of(ray, ray), 0.05);
		assertNotNull(once);
		assertNotNull(repeated);
		assertEquals(once.best.probability, repeated.best.probability, 1e-15);
		assertEquals(once.guidance.size(), repeated.guidance.size());
		for (int i = 0; i < once.guidance.size(); i++) {
			assertEquals(once.guidance.get(i).probability, repeated.guidance.get(i).probability, 1e-15);
		}
	}

	@Test
	void aChunkCornerAtTheMeasuredOriginCannotExplainAZeroLengthFlight() {
		EyeThrow atCornerOfChunk100 = new EyeThrow(1600, 0, 0, 1600, 0);
		StrongholdSolver.Result result = StrongholdSolver.solve(List.of(atCornerOfChunk100), 0.05);
		assertNotNull(result);
		for (StrongholdSolver.Candidate candidate : result.guidance) {
			assertFalse(candidate.chunkX == 100 && candidate.chunkZ == 0,
					"A zero-length bearing is undefined and must not score its own chunk");
		}
	}

	private static void assertFitsAll(StrongholdSolver.Result result, List<EyeThrow> throwsList,
			double configuredSigma) {
		for (StrongholdSolver.Candidate candidate : result.guidance) {
			for (EyeThrow t : throwsList) {
				double error = Math.abs(Angles.difference(Angles.bearingOf(
						candidate.chunkX * 16.0 - t.x, candidate.chunkZ * 16.0 - t.z), t.angle));
				assertTrue(error <= 5.0 * t.sigma(configuredSigma) + 1e-9,
						"A prediction must fit every bearing within five sigma, was " + error + " off");
			}
		}
		for (EyeThrow t : throwsList) {
			double error = Math.abs(Angles.difference(Angles.bearingOf(
					result.best.chunkX * 16.0 - t.x, result.best.chunkZ * 16.0 - t.z), t.angle));
			assertTrue(error <= 5.0 * t.sigma(configuredSigma) + 1e-9,
					"Best prediction must fit every bearing within five sigma, was " + error + " off");
		}
	}

	/** Stronghold chunks from the vanilla ring formula, including the final 9-of-10 ring. */
	private static List<int[]> strongholdChunks() {
		int[] count = {3, 6, 10, 15, 21, 28, 36, 9};
		List<int[]> chunks = new ArrayList<>();
		Random random = new Random(12345);
		for (int ring = 0; ring < count.length; ring++) {
			double offset = random.nextDouble() * Math.PI * 2;
			int slots = ring == count.length - 1 ? 10 : count[ring];
			for (int i = 0; i < count[ring]; i++) {
				double radius = 32.0 * (4 + 6 * ring) + (random.nextDouble() - 0.5) * 2.5 * 32.0;
				double angle = offset + i * Math.PI * 2 / slots;
				chunks.add(new int[]{(int) Math.round(Math.cos(angle) * radius),
						(int) Math.round(Math.sin(angle) * radius)});
			}
		}
		return chunks;
	}

	private static int[] nearest(List<int[]> chunks, double x, double z) {
		double fx = Math.floor(x);
		double fz = Math.floor(z);
		int[] best = chunks.get(0);
		double bestDistance = Double.MAX_VALUE;
		for (int[] chunk : chunks) {
			double dx = chunk[0] * 16.0 + 8.0 - fx;
			double dz = chunk[1] * 16.0 + 8.0 - fz;
			double distance = dx * dx + dz * dz;
			if (distance < bestDistance) {
				bestDistance = distance;
				best = chunk;
			}
		}
		return best;
	}

	/** A throw that starts ten blocks along the exact bearing to a chunk corner. */
	private static EyeThrow throwAt(double x, double z, int chunkX, int chunkZ) {
		double angle = Angles.bearingOf(chunkX * 16.0 - x, chunkZ * 16.0 - z);
		double dirX = -Math.sin(Math.toRadians(angle));
		double dirZ = Math.cos(Math.toRadians(angle));
		return new EyeThrow(x + dirX * 10, z + dirZ * 10, angle, x, z);
	}

	private static EyeThrow aimAt(double x, double z, int chunkX, int chunkZ) {
		return new EyeThrow(x, z, Angles.bearingOf(chunkX * 16.0 - x, chunkZ * 16.0 - z), x, z);
	}
}
