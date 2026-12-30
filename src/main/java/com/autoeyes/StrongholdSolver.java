package com.autoeyes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Bayesian stronghold solver inspired by Ninjabrain Bot: a prior over
 * stronghold chunks (rings, radial density, biome snapping) times a Gaussian
 * likelihood for every measured bearing. The eye targets the chunk corner
 * (chunkX * 16, chunkZ * 16); chat shows local (4, 4) in that chunk.
 *
 * <p>Candidate chunks are located by scanning the row ranges of each ring that
 * fall inside every throw's five-sigma bearing cone and nearest-stronghold
 * distance bound. Every feasible chunk is scored at most once, so broad error
 * settings and players far from spawn only widen those row ranges within the
 * fixed stronghold region instead of creating unbounded square walks.
 */
public final class StrongholdSolver {
	private static final int RINGS = StrongholdRings.RINGS;
	private static final int MAX_LISTED = 3;
	private static final int GUIDANCE_LIMIT = 24;
	private static final double MIN_SHOWN_PROBABILITY = 0.002;
	/** No stronghold fits the bearings this badly, so the measurements disagree. */
	private static final double MAX_FIT_SIGMA = 5.0;
	/**
	 * Largest chunk-centre distance from a ring's nominal band that can still
	 * receive positive integrated prior after rounding and biome snapping.
	 */
	private static final double RING_MARGIN = StrongholdRings.MAX_SHIFT;
	private static final double ANGLE_EPSILON = 1e-9;
	private static final double LINEAR_EPSILON = 1e-12;
	private static final double[] SUPPORT_MIN_SQ = new double[RINGS];
	private static final double[] SUPPORT_MAX_SQ = new double[RINGS];

	static {
		for (int k = 0; k < RINGS; k++) {
			double inner = Math.max(0.0, StrongholdRings.INNER[k] - RING_MARGIN);
			double outer = StrongholdRings.OUTER[k] + RING_MARGIN;
			SUPPORT_MIN_SQ[k] = inner * inner;
			SUPPORT_MAX_SQ[k] = outer * outer;
		}
	}

	private StrongholdSolver() {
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
		/**
		 * Highest-scoring chunks before the three-entry display list is trimmed,
		 * for weighted movement guidance.
		 */
		public final List<Candidate> guidance;

		Result(List<Candidate> candidates) {
			this(candidates, candidates);
		}

		Result(List<Candidate> candidates, List<Candidate> guidance) {
			this.candidates = candidates;
			this.best = candidates.get(0);
			this.guidance = guidance;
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

	/** One throw's effective blur, cone bounds, and nearest-stronghold cutoff. */
	private static final class Measurement {
		final EyeThrow eyeThrow;
		final double bearing;
		final double sigma;
		final double tolerance;
		final double floorPlayerX;
		final double floorPlayerZ;
		final double boundSq;
		final double originChunkX;
		final double originChunkZ;
		final boolean hasCone;
		final double a1;
		final double a2;
		final double d1;
		final double d2;
		final double base1;
		final double base2;

		Measurement(EyeThrow eyeThrow, double configuredSigma) {
			this.eyeThrow = eyeThrow;
			this.bearing = Angles.difference(eyeThrow.angle, 0.0);
			this.sigma = eyeThrow.sigma(configuredSigma);
			if (!Double.isFinite(sigma) || sigma <= 0.0) {
				throw new IllegalArgumentException("Effective bearing error must be finite and positive");
			}
			this.tolerance = MAX_FIT_SIGMA * sigma + ANGLE_EPSILON;
			this.floorPlayerX = Math.floor(eyeThrow.playerX);
			this.floorPlayerZ = Math.floor(eyeThrow.playerZ);
			double bound = StrongholdRings.maxDistanceBlocks(floorPlayerX, floorPlayerZ);
			if (!Double.isFinite(bound) || bound < 0.0) {
				bound = Double.POSITIVE_INFINITY;
			}
			this.boundSq = bound * bound;
			this.originChunkX = eyeThrow.x / 16.0;
			this.originChunkZ = eyeThrow.z / 16.0;
			this.hasCone = tolerance < 89.0;
			if (hasCone) {
				double tangent = Math.tan(Math.toRadians(tolerance));
				double dirX = -Math.sin(Math.toRadians(bearing));
				double dirZ = Math.cos(Math.toRadians(bearing));
				this.a1 = dirZ - tangent * dirX;
				this.a2 = -dirZ - tangent * dirX;
				this.d1 = -dirX - tangent * dirZ;
				this.d2 = dirX - tangent * dirZ;
				this.base1 = -originChunkX * a1;
				this.base2 = -originChunkX * a2;
			} else {
				this.a1 = 0.0;
				this.a2 = 0.0;
				this.d1 = 0.0;
				this.d2 = 0.0;
				this.base1 = 0.0;
				this.base2 = 0.0;
			}
		}
	}

	/** Streaming normalizer and fixed-size leaderboard; no per-chunk collections. */
	private static final class Scorer {
		final Measurement[] measurements;
		final StrongholdPrior.NearestWeighting nearestWeighting;
		final List<Scored> leaders = new ArrayList<>(GUIDANCE_LIMIT + 1);
		double maxLogWeight = Double.NEGATIVE_INFINITY;
		double sumExp = 0.0;
		int scoredCount = 0;

		Scorer(Measurement[] measurements, StrongholdPrior.NearestWeighting nearestWeighting) {
			this.measurements = measurements;
			this.nearestWeighting = nearestWeighting;
		}

		void scoreRow(int cz, int xStart, int xEnd, double allowedLo, double allowedHi) {
			if (xStart > xEnd) {
				return;
			}
			double low = Math.max(xStart, allowedLo - 1.0);
			double high = Math.min(xEnd, allowedHi + 1.0);
			if (low > high) {
				return;
			}
			int start = (int) Math.ceil(low);
			int end = (int) Math.floor(high);
			for (int cx = start; cx <= end; cx++) {
				score(cx, cz);
			}
		}

		private void score(int cx, int cz) {
			double cornerX = cx * 16.0;
			double cornerZ = cz * 16.0;
			double centerX = cornerX + 8.0;
			double centerZ = cornerZ + 8.0;
			double penalty = 0.0;
			for (Measurement m : measurements) {
				double dx = centerX - m.floorPlayerX;
				double dz = centerZ - m.floorPlayerZ;
				if (dx * dx + dz * dz > m.boundSq) {
					return;
				}
				double rayX = cornerX - m.eyeThrow.x;
				double rayZ = cornerZ - m.eyeThrow.z;
				if (rayX == 0.0 && rayZ == 0.0) {
					return; // A zero-length vector cannot explain a measured flight.
				}
				double delta = Angles.difference(Angles.bearingOf(rayX, rayZ), m.bearing);
				if (Math.abs(delta) > m.tolerance) {
					return;
				}
				double error = delta / m.sigma;
				penalty += 0.5 * error * error;
			}
			double prior = StrongholdPrior.density(cx, cz);
			if (!(prior > 0.0) || !Double.isFinite(prior)) {
				return;
			}
			double nearest = nearestWeighting.weight(cx, cz);
			if (!(nearest > 0.0) || !Double.isFinite(nearest)) {
				return;
			}
			double logWeight = Math.log(prior) + Math.log(nearest) - penalty;
			if (!Double.isFinite(logWeight)) {
				return;
			}
			scoredCount++;
			if (scoredCount == 1) {
				maxLogWeight = logWeight;
				sumExp = 1.0;
			} else if (logWeight > maxLogWeight) {
				sumExp = sumExp * Math.exp(maxLogWeight - logWeight) + 1.0;
				maxLogWeight = logWeight;
			} else {
				sumExp += Math.exp(logWeight - maxLogWeight);
			}
			if (leaders.size() == GUIDANCE_LIMIT && leaders.get(GUIDANCE_LIMIT - 1).logWeight >= logWeight) {
				return;
			}
			int index = 0;
			while (index < leaders.size() && leaders.get(index).logWeight >= logWeight) {
				index++;
			}
			if (index < GUIDANCE_LIMIT) {
				leaders.add(index, new Scored(cx, cz, logWeight));
				if (leaders.size() > GUIDANCE_LIMIT) {
					leaders.remove(GUIDANCE_LIMIT);
				}
			}
		}

		Result finish() {
			if (scoredCount == 0) {
				return null;
			}
			List<Candidate> guidance = new ArrayList<>(leaders.size());
			for (Scored chunk : leaders) {
				guidance.add(new Candidate(chunk.chunkX, chunk.chunkZ,
						Math.exp(chunk.logWeight - maxLogWeight) / sumExp));
			}
			List<Candidate> top = new ArrayList<>(MAX_LISTED);
			for (int i = 0; i < guidance.size() && top.size() < MAX_LISTED; i++) {
				Candidate candidate = guidance.get(i);
				if (!top.isEmpty() && candidate.probability < MIN_SHOWN_PROBABILITY) {
					break;
				}
				top.add(candidate);
			}
			return new Result(top, guidance);
		}
	}

	/** Returns null for empty measurements or when no chunk fits; rejects non-finite inputs. */
	public static Result solve(List<EyeThrow> throwsList, double sigma) {
		if (!Double.isFinite(sigma) || sigma <= 0.0) {
			throw new IllegalArgumentException("Bearing error must be finite and positive");
		}
		if (throwsList.isEmpty()) {
			return null;
		}
		// Identical observations at the same launch repeat the same codec rounding, not independent evidence.
		record Ray(double x, double z, double bearing, double playerX, double playerZ) {}
		var unique = new LinkedHashMap<Ray, Measurement>();
		for (EyeThrow t : throwsList) {
			if (t == null || !Double.isFinite(t.x) || !Double.isFinite(t.z) || !Double.isFinite(t.angle)
					|| !Double.isFinite(t.playerX) || !Double.isFinite(t.playerZ)) {
				throw new IllegalArgumentException("Throw coordinates and bearings must be finite");
			}
			Measurement m = new Measurement(t, sigma);
			Ray key = new Ray(t.x, t.z, m.bearing, t.playerX, t.playerZ);
			unique.merge(key, m, (a, b) -> a.sigma <= b.sigma ? a : b);
		}
		Measurement[] measurements = unique.values().toArray(Measurement[]::new);
		// Target selection happens from the thrower's position. The latest throw is
		// the reference for the approximate nearest-target prior; every candidate is
		// still gated by the per-throw nearest-distance bounds above.
		EyeThrow reference = throwsList.get(throwsList.size() - 1);
		StrongholdPrior.NearestWeighting nearestWeighting =
				StrongholdPrior.nearestWeighting(reference.playerX, reference.playerZ);
		Scorer scorer = new Scorer(measurements, nearestWeighting);
		for (int ring = 0; ring < RINGS; ring++) {
			double minSq = SUPPORT_MIN_SQ[ring];
			double maxSq = SUPPORT_MAX_SQ[ring];
			int zStart = (int) Math.floor(-Math.sqrt(maxSq)) - 1;
			int zEnd = (int) Math.ceil(Math.sqrt(maxSq)) + 1;
			for (int cz = zStart; cz <= zEnd; cz++) {
				double zSq = (double) cz * cz;
				if (zSq > maxSq) {
					continue;
				}
				double outerX = Math.sqrt(Math.max(0.0, maxSq - zSq));
				int outerLo = (int) Math.floor(-outerX) - 1;
				int outerHi = (int) Math.ceil(outerX) + 1;

				double allowedLo = Double.NEGATIVE_INFINITY;
				double allowedHi = Double.POSITIVE_INFINITY;
				for (Measurement m : measurements) {
					double centerDz = cz * 16.0 + 8.0 - m.floorPlayerZ;
					double remaining = m.boundSq - centerDz * centerDz;
					if (remaining < 0.0) {
						allowedLo = Double.POSITIVE_INFINITY;
						allowedHi = Double.NEGATIVE_INFINITY;
						break;
					}
					double reach = Math.sqrt(remaining);
					allowedLo = Math.max(allowedLo, (m.floorPlayerX - 8.0 - reach) / 16.0);
					allowedHi = Math.min(allowedHi, (m.floorPlayerX - 8.0 + reach) / 16.0);
					if (!m.hasCone) {
						continue;
					}
					double dz = cz - m.originChunkZ;
					double c1 = m.base1 + dz * m.d1;
					double c2 = m.base2 + dz * m.d2;
					if (Math.abs(m.a1) > LINEAR_EPSILON) {
						double bound = -c1 / m.a1;
						if (m.a1 > 0.0) {
							allowedHi = Math.min(allowedHi, bound);
						} else {
							allowedLo = Math.max(allowedLo, bound);
						}
					}
					if (Math.abs(m.a2) > LINEAR_EPSILON) {
						double bound = -c2 / m.a2;
						if (m.a2 > 0.0) {
							allowedHi = Math.min(allowedHi, bound);
						} else {
							allowedLo = Math.max(allowedLo, bound);
						}
					}
					if (allowedLo > allowedHi + 1e-8) {
						break;
					}
				}
				if (allowedLo > allowedHi + 1e-8) {
					continue;
				}

				if (zSq < minSq) {
					double innerX = Math.sqrt(minSq - zSq);
					int innerStart = (int) Math.floor(innerX);
					if (innerStart <= 0) {
						scorer.scoreRow(cz, outerLo, outerHi, allowedLo, allowedHi);
					} else {
						// The two sides do not overlap, so a boundary chunk is never scored twice.
						scorer.scoreRow(cz, outerLo, -innerStart, allowedLo, allowedHi);
						scorer.scoreRow(cz, innerStart, outerHi, allowedLo, allowedHi);
					}
				} else {
					scorer.scoreRow(cz, outerLo, outerHi, allowedLo, allowedHi);
				}
			}
		}
		return scorer.finish();
	}
}
