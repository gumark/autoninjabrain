package com.autoeyes;

import java.util.List;

/**
 * A suggested Overworld destination for the next throw. Moving sideways makes
 * the eye bearings of the remaining stronghold candidates spread apart, so the
 * following throw can tell them apart.
 *
 * <p>The score is the expected pairwise separation credit over the candidate
 * distribution: each pair contributes in proportion to both probabilities and
 * earns full credit once its chunk corners are at least
 * {@code max(0.05, 8 * sigma)} degrees apart. Partial credit selects the most
 * informative move when a split is out of reach. Stop short of a perfect
 * score so unlikely pairs don't send the player across a target boundary.
 */
public record ThrowGuidance(int x, int z) {
	private static final double MAX_MOVE = 600.0;
	/** Keeps the rounded destination safely inside the reset trigger distance. */
	private static final double RESET_MARGIN = 16.0;
	private static final double MIN_SEPARATION = 0.05;
	private static final double SEPARATION_SIGMAS = 8.0;
	private static final double TARGET_FRACTION = 0.98;
	private static final double SCORE_EPSILON = 1e-9;

	/**
	 * Returns a rounded destination block position perpendicular to the last
	 * throw's bearing, or null when no move can improve the distinction between
	 * at least two positively weighted candidates.
	 */
	public static ThrowGuidance suggest(EyeThrow last, List<StrongholdSolver.Candidate> candidates,
			double sigma, int resetDistance) {
		if (last == null || candidates == null || candidates.size() < 2) {
			return null;
		}
		if (!Double.isFinite(sigma) || sigma <= 0 || resetDistance <= 0) {
			return null;
		}
		if (!Double.isFinite(last.x) || !Double.isFinite(last.z) || !Double.isFinite(last.angle)
				|| !Double.isFinite(last.playerX) || !Double.isFinite(last.playerZ)) {
			return null;
		}
		int limit = (int) Math.floor(Math.min(MAX_MOVE, resetDistance - RESET_MARGIN));
		if (limit < 1) {
			return null;
		}

		int count = 0;
		double total = 0;
		for (StrongholdSolver.Candidate candidate : candidates) {
			if (candidate != null && Double.isFinite(candidate.probability) && candidate.probability > 0) {
				count++;
				total += candidate.probability;
			}
		}
		if (count < 2 || !Double.isFinite(total) || total <= 0) {
			return null;
		}

		double[] cornerX = new double[count];
		double[] cornerZ = new double[count];
		double[] weights = new double[count];
		double sumSquares = 0;
		int index = 0;
		for (StrongholdSolver.Candidate candidate : candidates) {
			if (candidate == null || !Double.isFinite(candidate.probability) || candidate.probability <= 0) {
				continue;
			}
			double weight = candidate.probability / total;
			cornerX[index] = candidate.chunkX * 16.0;
			cornerZ[index] = candidate.chunkZ * 16.0;
			weights[index] = weight;
			sumSquares += weight * weight;
			index++;
		}
		double maxScore = 1.0 - sumSquares;
		if (maxScore <= 0) {
			return null;
		}
		double needed = Math.max(MIN_SEPARATION, SEPARATION_SIGMAS * last.sigma(sigma));
		double[] bearings = new double[count];
		double bestScore = score(last.playerX, last.playerZ, cornerX, cornerZ, weights, needed, bearings);
		if (bestScore >= maxScore - SCORE_EPSILON) {
			// Already fully resolved; moving cannot add information.
			return null;
		}

		double radians = Math.toRadians(Angles.difference(last.angle, 0.0));
		double dirX = -Math.sin(radians);
		double dirZ = Math.cos(radians);
		double[] sideX = {dirZ, -dirZ};
		double[] sideZ = {-dirX, dirX};
		ThrowGuidance best = null;
		for (int distance = 1; distance <= limit; distance++) {
			for (int side = 0; side < 2; side++) {
				int x = roundedBlock(last.playerX + sideX[side] * distance);
				int z = roundedBlock(last.playerZ + sideZ[side] * distance);
				if (Math.hypot(x - last.playerX, z - last.playerZ) > limit) {
					continue;
				}
				double moveScore = score(x, z, cornerX, cornerZ, weights, needed, bearings);
				if (moveScore > bestScore + SCORE_EPSILON) {
					bestScore = moveScore;
					best = new ThrowGuidance(x, z);
				}
			}
			if (best != null && bestScore >= TARGET_FRACTION * maxScore) {
				break;
			}
		}
		return best;
	}

	private static double score(double px, double pz, double[] cornerX, double[] cornerZ,
			double[] weights, double needed, double[] bearings) {
		int count = weights.length;
		for (int i = 0; i < count; i++) {
			bearings[i] = Angles.bearingOf(cornerX[i] - px, cornerZ[i] - pz);
		}
		double score = 0;
		for (int i = 0; i < count; i++) {
			for (int j = i + 1; j < count; j++) {
				double separation = Math.abs(Angles.difference(bearings[i], bearings[j]));
				if (separation == 0) {
					continue;
				}
				double credit = separation >= needed ? 1.0 : separation / needed;
				score += 2.0 * weights[i] * weights[j] * credit;
			}
		}
		return score;
	}

	private static int roundedBlock(double value) {
		long rounded = Math.round(value);
		if (rounded < Integer.MIN_VALUE) {
			return Integer.MIN_VALUE;
		}
		if (rounded > Integer.MAX_VALUE) {
			return Integer.MAX_VALUE;
		}
		return (int) rounded;
	}
}
