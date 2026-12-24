package com.autoeyes;

import java.util.concurrent.atomic.AtomicReferenceArray;

import static com.autoeyes.StrongholdRings.MAX_SHIFT;
import static com.autoeyes.StrongholdRings.SNAPPING_RADIUS;

/**
 * Chunk prior used by the stronghold solver. Each chunk's mass is the integral
 * of the ring's radial density over the unit rounding cell centred on the chunk,
 * then convolved with the vanilla biome-snapping kernel.
 *
 * <p>Rows of the horizontally convolved grid are built lazily and stored only
 * over their non-zero intervals, so broad queries stay cheap without allocating
 * a full dense world-sized grid.
 */
final class StrongholdPrior {
	private static final int RINGS = StrongholdRings.RINGS;
	private static final double[] INNER = StrongholdRings.INNER.clone();
	private static final double[] OUTER = StrongholdRings.OUTER.clone();
	private static final double[] DENSITY_FACTOR = new double[RINGS];
	private static final double[] OFFSET_WEIGHT = new double[2 * SNAPPING_RADIUS + 1];
	private static final double INV_OFFSET_WEIGHT_SUM;
	private static final int MAX_RAW_COORD;
	private static final int H_MAX;
	private static final int RAW_OFFSET;
	private static final int RAW_GRID_WIDTH;
	private static final AtomicReferenceArray<Row> ROWS;

	private static final double[] GAUSS_X = {
			-0.9602898564975363, -0.7966664774136267, -0.5255324099163290, -0.1834346424956498,
			0.1834346424956498, 0.5255324099163290, 0.7966664774136267, 0.9602898564975363
	};
	private static final double[] GAUSS_W = {
			0.1012285362903763, 0.2223810344533745, 0.3137066458778873, 0.3626837833783620,
			0.3626837833783620, 0.3137066458778873, 0.2223810344533745, 0.1012285362903763
	};
	private static final double[] SMOOTH_X = {
			-0.8611363115940526, -0.3399810435848563,
			0.3399810435848563, 0.8611363115940526
	};
	private static final double[] SMOOTH_W = {
			0.3478548451374538, 0.6521451548625461,
			0.6521451548625461, 0.3478548451374538
	};

	static {
		double maxOuter = 0.0;
		for (int k = 0; k < RINGS; k++) {
			maxOuter = Math.max(maxOuter, OUTER[k]);
			DENSITY_FACTOR[k] = StrongholdRings.COUNT[k]
					/ ((OUTER[k] - INNER[k]) * 2.0 * Math.PI);
		}
		for (int i = -26; i <= 30; i++) {
			int offset = -(i >> 2);
			if (offset >= -SNAPPING_RADIUS && offset <= SNAPPING_RADIUS) {
				OFFSET_WEIGHT[offset + SNAPPING_RADIUS]++;
			}
		}
		double sum = 0.0;
		for (int k = -SNAPPING_RADIUS; k <= SNAPPING_RADIUS; k++) {
			for (int l = -SNAPPING_RADIUS; l <= SNAPPING_RADIUS; l++) {
				sum += weight(k) * weight(l);
			}
		}
		INV_OFFSET_WEIGHT_SUM = 1.0 / sum;
		MAX_RAW_COORD = (int) Math.floor(maxOuter + 0.5);
		H_MAX = MAX_RAW_COORD + SNAPPING_RADIUS;
		RAW_OFFSET = H_MAX + SNAPPING_RADIUS;
		RAW_GRID_WIDTH = 2 * (H_MAX + SNAPPING_RADIUS) + 1;
		ROWS = new AtomicReferenceArray<>(MAX_RAW_COORD + 1);
	}

	private StrongholdPrior() {
	}

	private static double weight(int offset) {
		return OFFSET_WEIGHT[offset + SNAPPING_RADIUS];
	}

	/**
	 * Prior probability mass of a stronghold chunk after chunk-area integration
	 * and biome-snapping convolution.
	 */
	static double density(int cx, int cz) {
		if (cx < -H_MAX || cx > H_MAX || cz < -H_MAX || cz > H_MAX) {
			return 0.0;
		}
		double sum = 0.0;
		for (int l = -SNAPPING_RADIUS; l <= SNAPPING_RADIUS; l++) {
			double wl = weight(l);
			int rowIndex = Math.abs(cz + l);
			if (rowIndex > MAX_RAW_COORD) {
				continue;
			}
			sum += wl * row(rowIndex).get(cx);
		}
		return sum * INV_OFFSET_WEIGHT_SUM;
	}

	/**
	 * Integrated radial density of the unit chunk cell centred on (cx, cz),
	 * before biome-snapping convolution.
	 */
	static double rawDensity(int cx, int cz) {
		if (cx < -MAX_RAW_COORD || cx > MAX_RAW_COORD
				|| cz < -MAX_RAW_COORD || cz > MAX_RAW_COORD) {
			return 0.0;
		}
		int ax = Math.abs(cx);
		int az = Math.abs(cz);
		double xMin = Math.max(0.0, ax - 0.5);
		double xMax = ax + 0.5;
		double zMin = Math.max(0.0, az - 0.5);
		double zMax = az + 0.5;
		double rMin = Math.hypot(xMin, zMin);
		double rMax = Math.hypot(xMax, zMax);
		double total = 0.0;
		for (int k = 0; k < RINGS; k++) {
			double inner = INNER[k];
			double outer = OUTER[k];
			if (rMax <= inner) {
				return total;
			}
			if (rMin >= outer) {
				continue;
			}
			// Ring gaps are much wider than a cell, so at most one ring overlaps.
			total += DENSITY_FACTOR[k] * cellRingIntegral(ax, az, inner, outer);
			break;
		}
		return total;
	}

	private static double cellRingIntegral(int ax, int az, double inner, double outer) {
		double x0 = ax == 0 ? 0.0 : ax - 0.5;
		double x1 = ax + 0.5;
		double z0 = az - 0.5;
		double z1 = az + 0.5;
		double factor = ax == 0 ? 2.0 : 1.0;
		double xMin = Math.max(0.0, ax - 0.5);
		double zMin = Math.max(0.0, az - 0.5);
		double rMin = Math.hypot(xMin, zMin);
		double rMax = Math.hypot(x1, az + 0.5);
		if (rMin >= inner && rMax <= outer) {
			return factor * integrateSmooth(x0, x1, z0, z1, inner, outer);
		}

		double[] splits = new double[16];
		int count = 0;
		splits[count++] = x0;
		splits[count++] = x1;
		for (int b = 0; b < 2; b++) {
			double radius = b == 0 ? inner : outer;
			double radiusSq = radius * radius;
			if (x0 < radius && radius < x1) {
				splits[count++] = radius;
			}
			for (int e = 0; e < 2; e++) {
				double edge = e == 0 ? z0 : z1;
				double d = radiusSq - edge * edge;
				if (d > 0.0) {
					double critical = Math.sqrt(d);
					if (x0 < critical && critical < x1) {
						splits[count++] = critical;
					}
				}
			}
		}
		for (int i = 1; i < count; i++) {
			double value = splits[i];
			int j = i - 1;
			while (j >= 0 && splits[j] > value) {
				splits[j + 1] = splits[j];
				j--;
			}
			splits[j + 1] = value;
		}
		double total = 0.0;
		double previous = splits[0];
		for (int i = 1; i < count; i++) {
			double current = splits[i];
			if (current > previous) {
				total += integrateX(previous, current, z0, z1, inner, outer);
				previous = current;
			}
		}
		return factor * total;
	}

	private static double integrateSmooth(double a, double b, double z0, double z1,
			double inner, double outer) {
		double mid = 0.5 * (a + b);
		double half = 0.5 * (b - a);
		double sum = 0.0;
		for (int i = 0; i < SMOOTH_X.length; i++) {
			sum += SMOOTH_W[i] * zIntegral(mid + half * SMOOTH_X[i], z0, z1, inner, outer);
		}
		return sum * half;
	}

	private static double integrateX(double a, double b, double z0, double z1, double inner, double outer) {
		double mid = 0.5 * (a + b);
		double half = 0.5 * (b - a);
		double sum = 0.0;
		for (int i = 0; i < GAUSS_X.length; i++) {
			sum += GAUSS_W[i] * zIntegral(mid + half * GAUSS_X[i], z0, z1, inner, outer);
		}
		return sum * half;
	}

	private static double zIntegral(double x, double z0, double z1, double inner, double outer) {
		double ax = Math.abs(x);
		if (ax >= outer) {
			return 0.0;
		}
		double outerZ = Math.sqrt(outer * outer - ax * ax);
		if (outerZ <= 0.0) {
			return 0.0;
		}
		double lo = ax < inner ? Math.sqrt(inner * inner - ax * ax) : 0.0;
		if (outerZ <= lo) {
			return 0.0;
		}
		double total = 0.0;
		if (z1 > 0.0) {
			double a = Math.max(0.0, z0);
			double lower = Math.max(a, lo);
			double upper = Math.min(z1, outerZ);
			if (upper > lower) {
				total += positiveIntegral(ax, lower, upper);
			}
		}
		if (z0 < 0.0) {
			double lower = Math.max(Math.max(0.0, -z1), lo);
			double upper = Math.min(-z0, outerZ);
			if (upper > lower) {
				total += positiveIntegral(ax, lower, upper);
			}
		}
		return total;
	}

	private static double positiveIntegral(double x, double lo, double hi) {
		if (hi <= lo) {
			return 0.0;
		}
		if (x == 0.0) {
			return Math.log(hi / lo);
		}
		return Math.log((hi + Math.hypot(x, hi)) / (lo + Math.hypot(x, lo)));
	}

	private static Row row(int z) {
		Row existing = ROWS.get(z);
		if (existing != null) {
			return existing;
		}
		Row built = buildRow(z);
		if (ROWS.compareAndSet(z, null, built)) {
			return built;
		}
		return ROWS.get(z);
	}

	private static Row buildRow(int z) {
		double[] raw = new double[RAW_GRID_WIDTH];
		for (int x = 0; x <= MAX_RAW_COORD; x++) {
			double value = rawDensity(x, z);
			if (value != 0.0) {
				raw[x + RAW_OFFSET] = value;
				raw[-x + RAW_OFFSET] = value;
			}
		}
		double[] h = new double[2 * H_MAX + 1];
		for (int x = -H_MAX; x <= H_MAX; x++) {
			int center = x + RAW_OFFSET;
			double sum = 0.0;
			for (int k = -SNAPPING_RADIUS; k <= SNAPPING_RADIUS; k++) {
				sum += weight(k) * raw[center + k];
			}
			h[x + H_MAX] = sum;
		}
		return Row.of(h, H_MAX);
	}

	/**
	 * Approximate probability that a candidate chunk is the nearest stronghold
	 * to a player. Precompute once per solve with
	 * {@link #nearestWeighting(double, double)}.
	 */
	static NearestWeighting nearestWeighting(double playerX, double playerZ) {
		return new NearestWeighting(playerX, playerZ);
	}

	static final class NearestWeighting {
		private final double playerChunkX;
		private final double playerChunkZ;
		private final double playerRadius;
		private final double[] nearestDistance = new double[RINGS];
		private final double[] farthestDistance = new double[RINGS];
		private final double[] inverseArea = new double[RINGS];

		private NearestWeighting(double playerX, double playerZ) {
			if (!Double.isFinite(playerX) || !Double.isFinite(playerZ)) {
				throw new IllegalArgumentException("Player coordinates must be finite");
			}
			// Center of chunk (cx, cz) is (cx + 0.5) * 16; store the player on
			// the same integer chunk lattice so distances compare directly.
			playerChunkX = (Math.floor(playerX) - 8.0) / 16.0;
			playerChunkZ = (Math.floor(playerZ) - 8.0) / 16.0;
			playerRadius = Math.hypot(playerChunkX, playerChunkZ);
			for (int k = 0; k < RINGS; k++) {
				// Use the entire reachable annulus for the competing structures. The raw
				// annulus alone would give a snapped outer-edge target zero survival.
				double inner = INNER[k] - MAX_SHIFT;
				double outer = OUTER[k] + MAX_SHIFT;
				nearestDistance[k] = Math.max(0.0, Math.max(inner - playerRadius, playerRadius - outer));
				farthestDistance[k] = playerRadius + outer;
				inverseArea[k] = 1.0 / (Math.PI * (outer * outer - inner * inner));
			}
		}

		/** Multiplicative prior weight in [0, 1] for a candidate chunk. */
		double weight(int cx, int cz) {
			double distance = Math.hypot(cx - playerChunkX, cz - playerChunkZ);
			int candidateRing = ringOf(Math.hypot(cx, cz));
			double logSurvival = 0.0;
			for (int k = 0; k < RINGS; k++) {
				int others = StrongholdRings.COUNT[k] - (k == candidateRing ? 1 : 0);
				if (others <= 0 || distance <= nearestDistance[k]) {
					continue;
				}
				if (distance >= farthestDistance[k]) {
					return 0.0;
				}
				double fraction = fractionInside(k, distance);
				if (fraction >= 1.0) {
					return 0.0;
				}
				if (fraction > 0.0) {
					logSurvival += others * Math.log1p(-fraction);
				}
			}
			return Math.exp(logSurvival);
		}

		private int ringOf(double radius) {
			for (int k = 0; k < RINGS - 1; k++) {
				if (radius < 0.5 * (OUTER[k] + INNER[k + 1])) {
					return k;
				}
			}
			return RINGS - 1;
		}

		private double fractionInside(int k, double distance) {
			double area = overlapArea(OUTER[k] + MAX_SHIFT, playerRadius, distance)
					- overlapArea(INNER[k] - MAX_SHIFT, playerRadius, distance);
			return Math.clamp(area * inverseArea[k], 0.0, 1.0);
		}

		/** Intersection area of two disks. */
		private static double overlapArea(double radius, double centerDistance, double otherRadius) {
			if (otherRadius <= 0.0) {
				return 0.0;
			}
			if (centerDistance >= radius + otherRadius) {
				return 0.0;
			}
			if (otherRadius >= centerDistance + radius) {
				return Math.PI * radius * radius;
			}
			if (radius >= centerDistance + otherRadius) {
				return Math.PI * otherRadius * otherRadius;
			}
			double radiusSq = radius * radius;
			double otherSq = otherRadius * otherRadius;
			double distanceSq = centerDistance * centerDistance;
			double alpha = Math.acos(clamp((distanceSq + radiusSq - otherSq)
					/ (2.0 * centerDistance * radius)));
			double beta = Math.acos(clamp((distanceSq + otherSq - radiusSq)
					/ (2.0 * centerDistance * otherRadius)));
			double term = (-centerDistance + radius + otherRadius)
					* (centerDistance + radius - otherRadius)
					* (centerDistance - radius + otherRadius)
					* (centerDistance + radius + otherRadius);
			return radiusSq * alpha + otherSq * beta - 0.5 * Math.sqrt(Math.max(0.0, term));
		}

		private static double clamp(double value) {
			if (value < -1.0) {
				return -1.0;
			}
			if (value > 1.0) {
				return 1.0;
			}
			return value;
		}
	}

	private static final class Row {
		private final int[] starts;
		private final int[] lengths;
		private final int[] offsets;
		private final double[] values;
		private final int maxX;

		private Row(int[] starts, int[] lengths, int[] offsets, double[] values, int maxX) {
			this.starts = starts;
			this.lengths = lengths;
			this.offsets = offsets;
			this.values = values;
			this.maxX = maxX;
		}

		static Row of(double[] rowValues, int maxX) {
			int nonzero = 0;
			for (double value : rowValues) {
				if (value != 0.0) {
					nonzero++;
				}
			}
			if (nonzero == 0) {
				return new Row(new int[0], new int[0], new int[0], new double[0], maxX);
			}
			int segments = 0;
			for (int i = 0; i < rowValues.length; i++) {
				if (rowValues[i] != 0.0 && (i == 0 || rowValues[i - 1] == 0.0)) {
					segments++;
				}
			}
			int[] starts = new int[segments];
			int[] lengths = new int[segments];
			int[] offsets = new int[segments];
			double[] values = new double[nonzero];
			int x = -maxX;
			int segment = 0;
			int index = 0;
			while (index < rowValues.length) {
				if (rowValues[index] == 0.0) {
					index++;
					x++;
					continue;
				}
				int start = x;
				int offset = segment == 0 ? 0 : offsets[segment - 1] + lengths[segment - 1];
				int length = 0;
				while (index < rowValues.length && rowValues[index] != 0.0) {
					values[offset + length] = rowValues[index];
					length++;
					index++;
					x++;
				}
				starts[segment] = start;
				lengths[segment] = length;
				offsets[segment] = offset;
				segment++;
			}
			return new Row(starts, lengths, offsets, values, maxX);
		}

		double get(int x) {
			if (x < -maxX || x > maxX || starts.length == 0) {
				return 0.0;
			}
			int low = 0;
			int high = starts.length - 1;
			while (low <= high) {
				int mid = (low + high) >>> 1;
				int start = starts[mid];
				if (x < start) {
					high = mid - 1;
				} else if (x >= start + lengths[mid]) {
					low = mid + 1;
				} else {
					return values[offsets[mid] + x - start];
				}
			}
			return 0.0;
		}
	}
}
