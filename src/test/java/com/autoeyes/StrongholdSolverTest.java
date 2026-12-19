package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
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
	}

	@Test
	void corridorKeepsTheNearestStrongholdChunkEverywhere() throws Exception {
		Method collect = StrongholdSolver.class.getDeclaredMethod("collectCandidates",
				List.class, double.class, double.class, EyeThrow.class);
		collect.setAccessible(true);
		Method bound = StrongholdSolver.class.getDeclaredMethod("maxDistanceBlocks", double.class, double.class);
		bound.setAccessible(true);
		Method pack = StrongholdSolver.class.getDeclaredMethod("pack", int.class, int.class);
		pack.setAccessible(true);
		List<int[]> chunks = strongholdChunks();
		double[][] players = {{0, 0}, {500, -300}, {1500, 1500}, {-2400, 800}, {4000, -4000},
				{12000, 6000}, {-100000, 50000}};
		for (double[] player : players) {
			int[] target = nearest(chunks, player[0], player[1]);
			double limit = (double) bound.invoke(null, player[0], player[1]);
			double targetDistance = Math.hypot(target[0] * 16.0 - player[0], target[1] * 16.0 - player[1]);
			assertTrue(targetDistance <= limit, "Distance bound must cover the nearest stronghold at "
					+ player[0] + ", " + player[1]);
			EyeThrow measured = throwAt(player[0], player[1], target[0], target[1]);
			@SuppressWarnings("unchecked")
			Set<Long> keys = (Set<Long>) collect.invoke(null, List.of(measured), 0.05, limit, measured);
			assertTrue(keys.contains(pack.invoke(null, target[0], target[1])),
					"Corridor must keep the stronghold chunk at " + player[0] + ", " + player[1]);
		}
	}

	@Test
	void rejectsBearingsThatNoStrongholdCanFit() {
		// Two eyes one degree apart cannot point at the same stronghold when the
		// bearing error is 0.05 degrees, so there is nothing to report. Scoring used
		// to normalise over the sliver where both corridors overlap instead.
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
			for (EyeThrow t : throwsList) {
				double error = Math.abs(Angles.difference(Angles.bearingOf(
						result.best.chunkX * 16.0 - t.x, result.best.chunkZ * 16.0 - t.z), t.angle));
				assertTrue(error <= 0.25, "A prediction must fit every bearing, was " + error + " off");
			}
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

	/** Stronghold chunks from the vanilla ring formula: 32 * (4 + 6k) +- 1.25 * 32 chunks. */
	private static List<int[]> strongholdChunks() {
		int[] count = {3, 6, 10, 15, 21, 28, 36, 9};
		List<int[]> chunks = new ArrayList<>();
		Random random = new Random(12345);
		for (int ring = 0; ring < count.length; ring++) {
			double offset = random.nextDouble() * Math.PI * 2;
			for (int i = 0; i < count[ring]; i++) {
				double radius = 32.0 * (4 + 6 * ring) + (random.nextDouble() - 0.5) * 2.5 * 32.0;
				double angle = offset + i * Math.PI * 2 / count[ring];
				chunks.add(new int[]{(int) Math.round(Math.cos(angle) * radius),
						(int) Math.round(Math.sin(angle) * radius)});
			}
		}
		return chunks;
	}

	private static int[] nearest(List<int[]> chunks, double x, double z) {
		int[] best = chunks.get(0);
		double bestDistance = Double.MAX_VALUE;
		for (int[] chunk : chunks) {
			double distance = Math.hypot(chunk[0] * 16.0 - x, chunk[1] * 16.0 - z);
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
