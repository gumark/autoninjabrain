package com.autoeyes;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Bayesian stronghold solver inspired by Ninjabrain Bot: a prior over
 * stronghold chunks (rings, radial density, biome snapping) times a Gaussian
 * likelihood for every measured bearing. The eye targets the chunk corner
 * (chunkX * 16, chunkZ * 16); the chat shows the chunk centre.
 *
 * Probabilities are approximate: the prior uses point samples instead of
 * integration across each chunk.
 */
public final class StrongholdSolver {
	private static final int RINGS = 8;
	private static final int SNAPPING_RADIUS = 7;
	private static final double RING_MARGIN = 11.0;
	private static final int MAX_LISTED = 3;
	private static final double MIN_SHOWN_PROBABILITY = 0.002;
	/** No stronghold fits the bearings this badly, so the measurements disagree. */
	private static final double MAX_FIT_SIGMA = 5.0;
	private static final double[] INNER = new double[RINGS];
	private static final double[] OUTER = new double[RINGS];
	private static final double[] INNER_SQ = new double[RINGS];
	private static final double[] OUTER_SQ = new double[RINGS];
	private static final double[] RING_MIN_SQ = new double[RINGS];
	private static final double[] RING_MAX_SQ = new double[RINGS];
	private static final double[] DENSITY_FACTOR = new double[RINGS];
	private static final int[] COUNT = new int[RINGS];
	private static final double[] OFFSET_WEIGHT = new double[2 * SNAPPING_RADIUS + 1];
	private static final double OFFSET_WEIGHT_SUM;

	static {
		int perRing = 1;
		int placed = 0;
		for (int k = 0; k < RINGS; k++) {
			perRing = perRing + 2 * perRing / (k + 1);
			perRing = Math.min(perRing, 128 - placed);
			placed += perRing;
			COUNT[k] = perRing;
			INNER[k] = 32.0 * ((4 + k * 6) - 1.25);
			OUTER[k] = 32.0 * ((4 + k * 6) + 1.25);
			INNER_SQ[k] = INNER[k] * INNER[k];
			OUTER_SQ[k] = OUTER[k] * OUTER[k];
			double min = INNER[k] - RING_MARGIN;
			double max = OUTER[k] + RING_MARGIN;
			RING_MIN_SQ[k] = min * min;
			RING_MAX_SQ[k] = max * max;
			DENSITY_FACTOR[k] = COUNT[k] / ((OUTER[k] - INNER[k]) * 2.0 * Math.PI);
		}

		// Biome snapping kernel, the offset probability used by Ninjabrain Bot.
		for (int i = -26; i <= 30; i++) {
			int offset = -(i >> 2);
			if (offset >= -SNAPPING_RADIUS && offset <= SNAPPING_RADIUS) {
				OFFSET_WEIGHT[offset + SNAPPING_RADIUS]++;
			}
		}
		double sum = 0;
		for (int k = -SNAPPING_RADIUS; k <= SNAPPING_RADIUS; k++) {
			for (int l = -SNAPPING_RADIUS; l <= SNAPPING_RADIUS; l++) {
				sum += weight(k) * weight(l);
			}
		}
		OFFSET_WEIGHT_SUM = sum;
	}

	private StrongholdSolver() {
	}

	private static double weight(int offset) {
		return OFFSET_WEIGHT[offset + SNAPPING_RADIUS];
	}

	public static final class Candidate {
		public final int chunkX;
		public final int chunkZ;
		public final double probability;

		Candidate(int chunkX, int chunkZ, double probability) {
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.probability = probability;
		}

		public int x() {
			return chunkX * 16 + 4;
		}

		public int z() {
			return chunkZ * 16 + 4;
		}

		public int netherX() {
			return (int) Math.round(x() / 8.0);
		}

		public int netherZ() {
			return (int) Math.round(z() / 8.0);
		}
	}

	public static final class Result {
		public final List<Candidate> candidates;
		public final Candidate best;

		Result(List<Candidate> candidates) {
			this.candidates = candidates;
			this.best = candidates.get(0);
		}
	}

	private static final class Scored {
		final int chunkX;
		final int chunkZ;
		final double logWeight;

		Scored(int chunkX, int chunkZ, double logWeight) {
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.logWeight = logWeight;
		}
	}

	/** Returns null for empty measurements or when no chunk fits; rejects non-finite inputs. */
	public static Result solve(List<EyeThrow> throwsList, double sigma) {
		if (!Double.isFinite(sigma) || sigma <= 0) {
			throw new IllegalArgumentException("Bearing error must be finite and positive");
		}
		if (throwsList.isEmpty()) {
			return null;
		}
		for (EyeThrow t : throwsList) {
			if (!Double.isFinite(t.x) || !Double.isFinite(t.z) || !Double.isFinite(t.angle)
					|| !Double.isFinite(t.playerX) || !Double.isFinite(t.playerZ)) {
				throw new IllegalArgumentException("Throw coordinates and bearings must be finite");
			}
		}
		EyeThrow reference = throwsList.get(throwsList.size() - 1);
		double maxDistance = maxDistanceBlocks(reference.playerX, reference.playerZ);
		Set<Long> keys = collectCandidates(throwsList, sigma, maxDistance, reference);

		double[] logWeights = new double[keys.size()];
		int scoredCount = 0;
		List<Scored> leaders = new ArrayList<>(MAX_LISTED + 1);
		for (long key : keys) {
			int cx = unpackX(key);
			int cz = unpackZ(key);
			double prior = prior(cx, cz);
			if (prior <= 0) {
				continue;
			}
			double logWeight = Math.log(prior);
			for (EyeThrow t : throwsList) {
				double delta = Angles.difference(Angles.bearingOf(cx * 16.0 - t.x, cz * 16.0 - t.z), t.angle);
				double error = delta / sigma;
				logWeight -= 0.5 * error * error;
			}
			if (!Double.isFinite(logWeight)) {
				continue;
			}
			logWeights[scoredCount++] = logWeight;
			int index = 0;
			while (index < leaders.size() && leaders.get(index).logWeight >= logWeight) {
				index++;
			}
			if (index < MAX_LISTED) {
				leaders.add(index, new Scored(cx, cz, logWeight));
				if (leaders.size() > MAX_LISTED) {
					leaders.remove(MAX_LISTED);
				}
			}
		}
		if (scoredCount == 0) {
			return null;
		}
		if (worstNormalizedError(leaders.get(0), throwsList, sigma) > MAX_FIT_SIGMA) {
			return null;
		}

		double max = leaders.get(0).logWeight;
		double sum = 0;
		for (int i = 0; i < scoredCount; i++) {
			sum += Math.exp(logWeights[i] - max);
		}

		List<Candidate> top = new ArrayList<>(MAX_LISTED);
		for (Scored chunk : leaders) {
			double probability = Math.exp(chunk.logWeight - max) / sum;
			if (!top.isEmpty() && probability < MIN_SHOWN_PROBABILITY) {
				break;
			}
			top.add(new Candidate(chunk.chunkX, chunk.chunkZ, probability));
		}
		return new Result(top);
	}

	/**
	 * Walks every measured ray and keeps the chunks around it, so the solver only
	 * scores a thin corridor instead of the whole ring.
	 */
	private static Set<Long> collectCandidates(List<EyeThrow> throwsList, double sigma, double maxDistance,
			EyeThrow reference) {
		Set<Long> keys = new LinkedHashSet<>();
		double maxDistanceSquared = maxDistance * maxDistance;
		// Include the corridor's maximum width around the outermost ring. This bounds
		// the walk by the stronghold region, even for players far outside the rings.
		double regionRadius = (OUTER[RINGS - 1] + RING_MARGIN + 26.0) * 16.0;
		for (EyeThrow t : throwsList) {
			double lateralSlope = Math.tan(Math.toRadians(Math.min(89.0, 3.0 * sigma)));
			double dirX = -Math.sin(Math.toRadians(t.angle));
			double dirZ = Math.cos(Math.toRadians(t.angle));
			double originOffset = Math.hypot(t.x - reference.playerX, t.z - reference.playerZ);
			double along = -(t.x * dirX + t.z * dirZ);
			double perpendicular = t.x * dirZ - t.z * dirX;
			if (Math.abs(perpendicular) > regionRadius) {
				continue;
			}
			double halfChord = Math.sqrt(Math.max(0, regionRadius * regionRadius - perpendicular * perpendicular));
			double start = Math.max(8.0, Math.floor((along - halfChord) / 8.0) * 8.0);
			double limit = Math.min(along + halfChord, maxDistance + originOffset + 32.0);
			int previousX = Integer.MIN_VALUE;
			int previousZ = Integer.MIN_VALUE;
			int previousSpan = -1;
			for (double distance = start; distance <= limit; distance += 8.0) {
				double px = t.x + dirX * distance;
				double pz = t.z + dirZ * distance;
				int baseX = (int) Math.floor(px / 16.0);
				int baseZ = (int) Math.floor(pz / 16.0);
				double lateral = Math.max(24.0, distance * lateralSlope);
				int span = Math.min(24, (int) Math.ceil((lateral + 16.0) / 16.0));
				if (baseX == previousX && baseZ == previousZ && span == previousSpan) {
					continue;
				}
				previousX = baseX;
				previousZ = baseZ;
				previousSpan = span;
				for (int dx = -span; dx <= span; dx++) {
					int cx = baseX + dx;
					// The eye points at the nearest stronghold, so nothing farther can be the target.
					double dxPlayer = cx * 16.0 - reference.playerX;
					double dxPlayerSq = dxPlayer * dxPlayer;
					if (dxPlayerSq > maxDistanceSquared) {
						continue;
					}
					for (int dz = -span; dz <= span; dz++) {
						int cz = baseZ + dz;
						double dzPlayer = cz * 16.0 - reference.playerZ;
						if (dxPlayerSq + dzPlayer * dzPlayer > maxDistanceSquared) {
							continue;
						}
						if (!inAnyRing(cx, cz)) {
							continue;
						}
						keys.add(pack(cx, cz));
					}
				}
			}
		}
		return keys;
	}

	/** Worst normalized bearing error of a chunk across all measurements. */
	private static double worstNormalizedError(Scored chunk, List<EyeThrow> throwsList, double sigma) {
		double worst = 0;
		for (EyeThrow t : throwsList) {
			double delta = Angles.difference(
					Angles.bearingOf(chunk.chunkX * 16.0 - t.x, chunk.chunkZ * 16.0 - t.z), t.angle);
			worst = Math.max(worst, Math.abs(delta) / sigma);
		}
		return worst;
	}

	/** Largest distance (blocks) the nearest stronghold can be from the player. */
	private static double maxDistanceBlocks(double playerX, double playerZ) {
		double r = Math.hypot(playerX, playerZ) / 16.0;
		double best = Double.POSITIVE_INFINITY;
		for (int k = 0; k < RINGS; k++) {
			double cos = Math.cos(Math.PI / COUNT[k]);
			double inner = INNER[k] * INNER[k] + r * r - 2.0 * r * INNER[k] * cos;
			double outer = OUTER[k] * OUTER[k] + r * r - 2.0 * r * OUTER[k] * cos;
			best = Math.min(best, Math.sqrt(Math.max(inner, outer)));
		}
		return (best + Math.sqrt(2.0) * (SNAPPING_RADIUS + 0.5)) * 16.0;
	}

	private static boolean inAnyRing(int cx, int cz) {
		double radiusSq = (double) cx * cx + (double) cz * cz;
		for (int k = 0; k < RINGS; k++) {
			if (radiusSq >= RING_MIN_SQ[k] && radiusSq <= RING_MAX_SQ[k]) {
				return true;
			}
		}
		return false;
	}

	/** Prior of a chunk: ring density convolved with the biome snapping kernel. */
	private static double prior(int cx, int cz) {
		double sum = 0;
		for (int k = -SNAPPING_RADIUS; k <= SNAPPING_RADIUS; k++) {
			double wk = weight(k);
			for (int l = -SNAPPING_RADIUS; l <= SNAPPING_RADIUS; l++) {
				sum += rawDensity(cx + k, cz + l) * wk * weight(l);
			}
		}
		return sum / OFFSET_WEIGHT_SUM;
	}

	private static double rawDensity(double cx, double cz) {
		double radiusSq = cx * cx + cz * cz;
		for (int k = 0; k < RINGS; k++) {
			if (radiusSq <= INNER_SQ[k]) {
				return 0;
			}
			if (radiusSq < OUTER_SQ[k]) {
				return DENSITY_FACTOR[k] / Math.sqrt(radiusSq);
			}
		}
		return 0;
	}

	private static long pack(int cx, int cz) {
		return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
	}

	private static int unpackX(long key) {
		return (int) (key >> 32);
	}

	private static int unpackZ(long key) {
		return (int) key;
	}
}
