package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThrowGuidanceTest {
	@Test
	void returnsNullWhenNoUsefulMoveExists() {
		EyeThrow last = launch(0, 0, 0);
		List<StrongholdSolver.Candidate> pair = List.of(candidate(0, 25, 0.5), candidate(0, 26, 0.5));

		assertNull(ThrowGuidance.suggest(null, pair, 0.05, 1000));
		assertNull(ThrowGuidance.suggest(last, null, 0.05, 1000));
		assertNull(ThrowGuidance.suggest(last, List.of(), 0.05, 1000));
		assertNull(ThrowGuidance.suggest(last, List.of(candidate(0, 25, 1.0)), 0.05, 1000));
		for (double sigma : new double[]{0, -0.05, Double.NaN, Double.POSITIVE_INFINITY}) {
			assertNull(ThrowGuidance.suggest(last, pair, sigma, 1000));
		}
		assertNull(ThrowGuidance.suggest(last, pair, 0.05, 16));
		assertNull(ThrowGuidance.suggest(last, pair, 0.05, 0));
		assertNull(ThrowGuidance.suggest(last, pair, 0.05, -100));
		assertNull(ThrowGuidance.suggest(last, List.of(candidate(0, 25, 0), candidate(0, 26, 1)), 0.05, 1000));
		assertNull(ThrowGuidance.suggest(last, List.of(candidate(0, 25, Double.NaN),
				candidate(0, 26, 0.5)), 0.05, 1000));
		assertNull(ThrowGuidance.suggest(last, List.of(candidate(0, 25, 0.5),
				candidate(0, 25, 0.5)), 0.05, 1000));
		assertNull(ThrowGuidance.suggest(new EyeThrow(Double.NaN, 0, 0, 0, 0), pair, 0.05, 1000));
		// These two are already far enough apart at the launch point (>= 8 sigma).
		assertNull(ThrowGuidance.suggest(last, List.of(candidate(0, 100, 0.5),
				candidate(4, 150, 0.5)), 0.05, 1000));
	}

	@Test
	void perFlightErrorFloorWidensTheSeparationTarget() {
		List<StrongholdSolver.Candidate> pair = List.of(candidate(0, 100, 0.5), candidate(4, 150, 0.5));
		EyeThrow precise = launch(0, 0, 0);
		EyeThrow uncertain = new EyeThrow(0, 0, 0, 0, 0, 0.5);
		assertNull(ThrowGuidance.suggest(precise, pair, 0.05, 1000));
		ThrowGuidance move = ThrowGuidance.suggest(uncertain, pair, 0.05, 1000);
		assertNotNull(move, "A flight floor must contribute to the separation target");
		assertTrue(distance(move, uncertain) > 0 && distance(move, uncertain) <= 600);
	}

	@Test
	void smallResetDistanceCapsTheMoveAndTinyResetHasNoAnswer() {
		EyeThrow last = launch(0, 0, 0);
		List<StrongholdSolver.Candidate> sameRay = List.of(candidate(0, 25, 0.5), candidate(0, 26, 0.5));

		ThrowGuidance full = ThrowGuidance.suggest(last, sameRay, 0.5, 1000);
		assertNotNull(full);
		assertTrue(distance(full, last) > 350 && distance(full, last) < 450,
				"Unattainable split should peak around 408 blocks, was " + full);

		ThrowGuidance small = ThrowGuidance.suggest(last, sameRay, 0.5, 100);
		assertNotNull(small);
		double smallDistance = distance(small, last);
		assertTrue(smallDistance > 0 && smallDistance <= 100 - 8,
				"Move must stay safely inside a 100 block reset distance, was " + small);
		assertTrue(smallDistance < distance(full, last));

		ThrowGuidance tighter = ThrowGuidance.suggest(last, sameRay, 0.5, 40);
		assertNotNull(tighter);
		assertTrue(distance(tighter, last) <= 40 - 8, "Move must shrink with reset distance: " + tighter);

		assertNull(ThrowGuidance.suggest(last, sameRay, 0.5, 16));
		assertNull(ThrowGuidance.suggest(last, sameRay, 0.5, 10));
	}

	@Test
	void roundedDiagonalDestinationStaysInsideTheMovementLimit() {
		EyeThrow last = launch(-0.25, -0.25, -45);
		List<StrongholdSolver.Candidate> pair = List.of(candidate(100, 100, 0.5), candidate(101, 101, 0.5));
		ThrowGuidance guidance = ThrowGuidance.suggest(last, pair, 1.0, 100);
		assertNotNull(guidance);
		assertTrue(distance(guidance, last) <= 84);
	}

	@Test
	void unattainableSplitChoosesTheMostInformativeDistanceNotTheMaximum() {
		// The corners are 400 and 416 blocks straight south. At sigma 0.5 the
		// desired 4 degree split is unreachable; angular separation peaks near 408
		// blocks and is smaller at the 600 block limit. Equal weights and symmetric
		// sides make the left scan win the tie.
		EyeThrow last = launch(0, 0, 0);
		List<StrongholdSolver.Candidate> sameRay = List.of(candidate(0, 25, 0.5), candidate(0, 26, 0.5));

		ThrowGuidance guidance = ThrowGuidance.suggest(last, sameRay, 0.5, 1000);
		assertNotNull(guidance);
		double moved = distance(guidance, last);
		assertTrue(moved > 390 && moved < 425, "Expected the parallax peak near 408, was " + guidance);
		assertTrue(moved < 590, "Must not blindly walk to the 600 block limit");
		assertEquals(0, guidance.z());
	}

	@Test
	void shortUsefulMoveStopsOncePairsAreFullySeparated() {
		EyeThrow last = launch(0, 0, 0);
		List<StrongholdSolver.Candidate> sameRay = List.of(candidate(0, 25, 0.5), candidate(0, 26, 0.5));

		ThrowGuidance guidance = ThrowGuidance.suggest(last, sameRay, 0.05, 1000);
		assertNotNull(guidance);
		double moved = distance(guidance, last);
		assertTrue(moved > 0 && moved < 120, "Expected the shortest 0.4 degree split, was " + guidance);
		assertEquals(0, guidance.z());
		assertTrue(guidance.x() > 0);
	}

	@Test
	void anUnlikelyNeighborDoesNotForceAHundredsOfBlocksDetour() {
		EyeThrow last = launch(0, 0, 0);
		var choices = List.of(candidate(0, 25, 0.5), candidate(0, 50, 0.499), candidate(0, 51, 0.001));
		ThrowGuidance move = ThrowGuidance.suggest(last, choices, 0.05, 1000);
		assertNotNull(move);
		assertTrue(distance(move, last) < 16);
		double near = Angles.bearingOf(-move.x(), 400 - move.z());
		double far = Angles.bearingOf(-move.x(), 800 - move.z());
		assertTrue(Math.abs(Angles.difference(near, far)) >= 0.4);
	}

	@Test
	void choosesTheSideThatSeparatesTheWeightedCandidates() {
		EyeThrow last = launch(0, 0, 0);

		ThrowGuidance left = ThrowGuidance.suggest(last, List.of(candidate(0, 100, 0.5),
				candidate(4, 150, 0.5)), 0.5, 1000);
		assertNotNull(left);
		assertTrue(left.x() > 0, "Left of a south bearing is east: " + left);
		assertEquals(0, left.z());

		ThrowGuidance right = ThrowGuidance.suggest(last, List.of(candidate(0, 100, 0.5),
				candidate(-4, 150, 0.5)), 0.5, 1000);
		assertNotNull(right);
		assertTrue(right.x() < 0, "Right of a south bearing is west: " + right);
		assertEquals(0, right.z());
	}

	@Test
	void evaluatesPerpendicularMovementForANonCardinalBearing() {
		// Bearing along direction (3, 4), with both candidate corners on that ray.
		double bearing = Angles.bearingOf(48, 64);
		EyeThrow last = launch(0, 0, bearing);
		ThrowGuidance guidance = ThrowGuidance.suggest(last, List.of(
				candidate(3, 4, 0.5), candidate(6, 8, 0.5)), 0.5, 1000);
		assertNotNull(guidance);

		double dirX = 0.6;
		double dirZ = 0.8;
		double leftX = dirZ;
		double leftZ = -dirX;
		double sideDot = guidance.x() * leftX + guidance.z() * leftZ;
		double forwardDot = guidance.x() * dirX + guidance.z() * dirZ;
		assertTrue(sideDot > 0, "Destination must be on the left side: " + guidance);
		assertTrue(Math.abs(forwardDot) < sideDot / 2,
				"Destination must be mostly perpendicular to the throw: " + guidance);
	}

	@Test
	void weightingChangesWhichSideIsChosen() {
		EyeThrow last = launch(0, 0, 0);
		int[][] chunks = {{0, 100}, {4, 150}, {0, 120}, {-8, 180}};

		ThrowGuidance heavyFirstPair = ThrowGuidance.suggest(last,
				candidates(chunks, new double[]{0.49, 0.49, 0.01, 0.01}), 0.75, 300);
		assertNotNull(heavyFirstPair);
		assertTrue(heavyFirstPair.x() > 0, "Heavy east pair should favor the left move: " + heavyFirstPair);

		List<StrongholdSolver.Candidate> secondWeights = candidates(chunks,
				new double[]{0.01, 0.01, 0.49, 0.49});
		ThrowGuidance heavySecondPair = ThrowGuidance.suggest(last, secondWeights, 0.75, 300);
		assertNotNull(heavySecondPair);
		assertTrue(heavySecondPair.x() < 0, "Heavy west pair should favor the right move: " + heavySecondPair);

		List<StrongholdSolver.Candidate> reversed = new ArrayList<>(secondWeights);
		Collections.reverse(reversed);
		assertEquals(heavySecondPair, ThrowGuidance.suggest(last, reversed, 0.75, 300),
				"Result must not depend on candidate list order");
	}

	private static EyeThrow launch(double x, double z, double bearing) {
		return new EyeThrow(x, z, bearing, x, z);
	}

	private static StrongholdSolver.Candidate candidate(int chunkX, int chunkZ, double probability) {
		return new StrongholdSolver.Candidate(chunkX, chunkZ, probability);
	}

	private static List<StrongholdSolver.Candidate> candidates(int[][] chunks, double[] probabilities) {
		List<StrongholdSolver.Candidate> result = new ArrayList<>();
		for (int i = 0; i < chunks.length; i++) {
			result.add(candidate(chunks[i][0], chunks[i][1], probabilities[i]));
		}
		return result;
	}

	private static double distance(ThrowGuidance guidance, EyeThrow last) {
		return Math.hypot(guidance.x() - last.playerX, guidance.z() - last.playerZ);
	}
}
