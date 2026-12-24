package com.autoeyes;

/**
 * Vanilla stronghold ring geometry and a conservative nearest-stronghold
 * distance bound.
 *
 * <p>Minecraft 26.2's {@code ChunkGeneratorStructureState.generateRingPositions}
 * places 128 strongholds on eight concentric rings around the origin. Each
 * placement uses a base radius of {@code 32 * (4 + 6 * ring)} chunks with
 * {@code +-1.25 * 32} chunks of radial jitter, then snaps the chunk to a
 * preferred biome within 112 blocks (7 chunks). The angular spread starts at 3
 * and grows to {@code min(128 - placed, spread + 2 * spread / (ring + 1))}.
 * The final ring therefore starts with a spread of 10 but emits only the nine
 * remaining placements, leaving one missing slot and a 72-degree gap.
 */
final class StrongholdRings {
	static final int RINGS = 8;
	static final double[] INNER = new double[RINGS];
	static final double[] OUTER = new double[RINGS];
	static final int[] COUNT = {3, 6, 10, 15, 21, 28, 36, 9};

	static final int SNAPPING_RADIUS = 7;
	static final double MAX_SHIFT = Math.sqrt(2.0) * (SNAPPING_RADIUS + 0.5);
	private static final double CHUNK_BLOCKS = 16.0;
	/**
	 * Largest displacement, in chunks, from a ring's continuous placement point
	 * to the final rounded and snapped chunk centre. Rounding plus the half-chunk
	 * offset to the centre can move each axis by up to one chunk, and biome
	 * snapping can move each chunk coordinate by up to seven chunks.
	 */
	private static final double PLACEMENT_MARGIN = Math.sqrt(2.0) * (SNAPPING_RADIUS + 1.0);

	static {
		for (int k = 0; k < RINGS; k++) {
			INNER[k] = 32.0 * ((4 + k * 6) - 1.25);
			OUTER[k] = 32.0 * ((4 + k * 6) + 1.25);
		}
	}

	private StrongholdRings() {
	}

	/**
	 * Conservative upper bound, in blocks, on the distance from the player's
	 * floored block position to the centre (+8, +8) of the nearest vanilla
	 * stronghold chunk.
	 */
	static double maxDistanceBlocks(double playerX, double playerZ) {
		double r = Math.hypot(Math.floor(playerX), Math.floor(playerZ)) / CHUNK_BLOCKS;
		double best = Double.POSITIVE_INFINITY;
		for (int k = 0; k < RINGS; k++) {
			// The final ring's nine placements use the ten-slot pitch of 36
			// degrees, so its worst direction lies 36 degrees from a stronghold
			// in the middle of the 72-degree gap. Other rings are evenly spaced.
			double halfGap = k == RINGS - 1
					? 2.0 * Math.PI / (COUNT[k] + 1)
					: Math.PI / COUNT[k];
			double cos = Math.cos(halfGap);
			double inner = INNER[k] * INNER[k] + r * r - 2.0 * r * INNER[k] * cos;
			double outer = OUTER[k] * OUTER[k] + r * r - 2.0 * r * OUTER[k] * cos;
			best = Math.min(best, Math.sqrt(Math.max(inner, outer)));
		}
		return (best + PLACEMENT_MARGIN) * CHUNK_BLOCKS;
	}
}
