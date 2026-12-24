package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class StrongholdRingsTest {
	private static final int[] VANILLA_COUNTS = {3, 6, 10, 15, 21, 28, 36, 9};

	@Test
	void ringConstantsMatchVanillaGeneration() {
		assertEquals(8, StrongholdRings.RINGS);
		assertArrayEquals(VANILLA_COUNTS, StrongholdRings.COUNT);
		assertEquals(StrongholdRings.RINGS, StrongholdRings.INNER.length);
		assertEquals(StrongholdRings.RINGS, StrongholdRings.OUTER.length);
		int total = 0;
		for (int k = 0; k < StrongholdRings.RINGS; k++) {
			assertEquals(32.0 * ((4 + k * 6) - 1.25), StrongholdRings.INNER[k], 1e-12);
			assertEquals(32.0 * ((4 + k * 6) + 1.25), StrongholdRings.OUTER[k], 1e-12);
			assertTrue(StrongholdRings.INNER[k] < StrongholdRings.OUTER[k]);
			total += StrongholdRings.COUNT[k];
		}
		assertEquals(128, total);
	}

	@Test
	void vanillaGeometryPlacesNineStrongholdsAtTenSlotPitchOnLastRing() {
		List<Placement> placements = vanillaStrongholds(75);
		assertEquals(128, placements.size());
		int[] counts = new int[StrongholdRings.RINGS];
		int[] spreads = new int[StrongholdRings.RINGS];
		for (Placement placement : placements) {
			counts[placement.ring]++;
			spreads[placement.ring] = placement.spread;
			assertTrue(placement.radius >= StrongholdRings.INNER[placement.ring] - 1e-9);
			assertTrue(placement.radius <= StrongholdRings.OUTER[placement.ring] + 1e-9);
		}
		assertArrayEquals(VANILLA_COUNTS, counts);
		assertArrayEquals(new int[]{3, 6, 10, 15, 21, 28, 36, 10}, spreads);

		List<Placement> lastRing = new ArrayList<>();
		for (Placement placement : placements) {
			if (placement.ring == StrongholdRings.RINGS - 1) {
				lastRing.add(placement);
			}
		}
		lastRing.sort(Comparator.comparingDouble(placement -> normalizeAngle(placement.angle)));
		assertEquals(9, lastRing.size());
		int wideGaps = 0;
		for (int i = 0; i < lastRing.size(); i++) {
			double current = normalizeAngle(lastRing.get(i).angle);
			double next = normalizeAngle(lastRing.get((i + 1) % lastRing.size()).angle);
			double gap = Math.toDegrees((next - current + Math.PI * 2.0) % (Math.PI * 2.0));
			if (Math.abs(gap - 72.0) < 1e-6) {
				wideGaps++;
			} else {
				assertEquals(36.0, gap, 1e-6);
			}
		}
		assertEquals(1, wideGaps);
	}

	@Test
	void farPlayerAtSeed75KeepsGeneratedCentersInsideBound() {
		List<Placement> placements = vanillaStrongholds(75);
		int maxChunkX = Integer.MIN_VALUE;
		Placement rightmost = null;
		for (Placement placement : placements) {
			if (placement.chunkX > maxChunkX) {
				maxChunkX = placement.chunkX;
				rightmost = placement;
			}
		}
		assertEquals(1272, maxChunkX);
		assertNotNull(rightmost);
		double flooredX = Math.floor(100000.0);
		double flooredZ = Math.floor(0.0);
		double farCenterDistance = Math.hypot(
				rightmost.chunkX * 16.0 + 8.0 - flooredX,
				rightmost.chunkZ * 16.0 + 8.0 - flooredZ);
		double bound = StrongholdRings.maxDistanceBlocks(100000.0, 0.0);
		assertTrue(bound >= farCenterDistance,
				"New bound " + bound + " must cover the rightmost generated center at " + farCenterDistance);
		assertTrue(bound > 79029.78601363866,
				"Old ring bound required cornerX >= 20970 and clipped every valid chunk");
		assertTrue(100000.0 - bound < maxChunkX * 16.0 + 8.0,
				"New bound must reach the chunk center, not just the corner");
		assertTrue(nearestCenterDistance(placements, flooredX, flooredZ) <= bound);
	}

	@Test
	void boundCoversCenterRoundingAndMaxBiomeSnapping() {
		// Ring 0 accepts any continuous radius in [88, 168) chunks. At 45 degrees
		// with coordinates (118.7, 118.7), the raw radius is 167.87 chunks; the
		// chunk rounds to (119, 119), its centre is (119.5, 119.5), and a biome at
		// +7 chunks on both axes gives a final centre at (126.5, 126.5) chunks.
		double rawRadius = Math.hypot(118.7, 118.7);
		assertTrue(rawRadius > StrongholdRings.INNER[0] && rawRadius < StrongholdRings.OUTER[0]);
		assertEquals(119L, Math.round(118.7));
		double centerX = (119 + 7) * 16.0 + 8.0;
		double centerZ = (119 + 7) * 16.0 + 8.0;
		double centerDistance = Math.hypot(centerX, centerZ);
		double bound = StrongholdRings.maxDistanceBlocks(0.0, 0.0);
		assertTrue(centerDistance <= bound,
				"Center rounding and biome snap distance " + centerDistance + " must fit within " + bound);
	}

	@Test
	void boundUsesFlooredPlayerCoordinates() {
		double[][] samples = {
				{1234.9, -567.1},
				{-0.5, -0.5},
				{-100000.75, 50000.25},
				{0.99, -0.01},
				{1500.5, 1500.5}
		};
		for (double[] sample : samples) {
			double px = sample[0];
			double pz = sample[1];
			assertEquals(StrongholdRings.maxDistanceBlocks(Math.floor(px), Math.floor(pz)),
					StrongholdRings.maxDistanceBlocks(px, pz), 0.0);
		}
		// Casting -0.5 toward zero would use (0, 0), while flooring uses (-1, 0).
		assertEquals(StrongholdRings.maxDistanceBlocks(-1.0, 0.0),
				StrongholdRings.maxDistanceBlocks(-0.5, 0.0), 0.0);
		assertTrue(StrongholdRings.maxDistanceBlocks(-0.5, 0.0)
				< StrongholdRings.maxDistanceBlocks(0.0, 0.0));
	}

	@Test
	void boundCoversRandomVanillaWorldsInEveryQuadrant() {
		List<Long> seeds = new ArrayList<>();
		for (long seed = 1; seed <= 32; seed++) {
			seeds.add(seed);
		}
		for (long seed : new long[]{0, 75, -1, -75, 987654321L}) {
			seeds.add(seed);
		}
		Random random = new Random(20261223L);
		double[][] players = new double[31][];
		double[][] fixed = {
				{0.0, 0.0},
				{0.9, -0.1},
				{-0.5, -0.5},
				{500.0, -300.0},
				{1500.2, 1500.8},
				{-2400.7, 800.2},
				{4000.0, -4000.0},
				{12000.0, 6000.0},
				{-100000.4, 50000.6},
				{100000.9, -0.2},
				{-75000.0, -90000.0}
		};
		for (int i = 0; i < fixed.length; i++) {
			players[i] = fixed[i];
		}
		for (int i = fixed.length; i < players.length; i++) {
			players[i] = new double[]{
					random.nextDouble() * 300000.0 - 150000.0,
					random.nextDouble() * 300000.0 - 150000.0
			};
		}

		for (long seed : seeds) {
			List<Placement> placements = vanillaStrongholds(seed);
			assertEquals(128, placements.size());
			for (double[] player : players) {
				double floorX = Math.floor(player[0]);
				double floorZ = Math.floor(player[1]);
				double bound = StrongholdRings.maxDistanceBlocks(player[0], player[1]);
				double nearest = Double.POSITIVE_INFINITY;
				for (Placement placement : placements) {
					double centerX = placement.chunkX * 16.0 + 8.0;
					double centerZ = placement.chunkZ * 16.0 + 8.0;
					// Farthest corner of the +/-7 chunk biome-snap range from the
					// floored player. Covering this covers every snapping choice.
					double snappedX = centerX + (centerX >= floorX ? 7.0 : -7.0) * 16.0;
					double snappedZ = centerZ + (centerZ >= floorZ ? 7.0 : -7.0) * 16.0;
					double distance = Math.hypot(snappedX - floorX, snappedZ - floorZ);
					if (distance < nearest) {
						nearest = distance;
					}
				}
				assertTrue(nearest <= bound + 1e-6,
						"seed=" + seed + " player=(" + player[0] + ", " + player[1] + ") nearest="
								+ nearest + " bound=" + bound);
			}
		}
	}

	/**
	 * Minecraft 26.2 ChunkGeneratorStructureState.generateRingPositions with
	 * the vanilla stronghold counts, distance and spread. RandomSource.create()
	 * is a legacy Java LCG, and fork() consumes nextLong() for the biome search.
	 */
	private static List<Placement> vanillaStrongholds(long seed) {
		Random random = new Random(seed);
		double angle = random.nextDouble() * Math.PI * 2.0;
		int zeroBasedIndex = 0;
		int ring = 0;
		int placed = 0;
		int spread = 3;
		List<Placement> placements = new ArrayList<>(128);
		while (placed < 128) {
			double radius = 32.0 * (4 + 6 * ring) + (random.nextDouble() - 0.5) * 2.5 * 32.0;
			int chunkX = (int) Math.round(Math.cos(angle) * radius);
			int chunkZ = (int) Math.round(Math.sin(angle) * radius);
			placements.add(new Placement(ring, chunkX, chunkZ, angle, radius, spread));
			random.nextLong();
			angle += Math.PI * 2.0 / spread;
			zeroBasedIndex++;
			if (zeroBasedIndex == spread) {
				ring++;
				zeroBasedIndex = 0;
				spread = spread + 2 * spread / (ring + 1);
				spread = Math.min(spread, 128 - placed);
				angle += random.nextDouble() * Math.PI * 2.0;
			}
			placed++;
		}
		return placements;
	}

	private static double nearestCenterDistance(List<Placement> placements, double floorX, double floorZ) {
		double nearest = Double.POSITIVE_INFINITY;
		for (Placement placement : placements) {
			double distance = Math.hypot(
					placement.chunkX * 16.0 + 8.0 - floorX,
					placement.chunkZ * 16.0 + 8.0 - floorZ);
			if (distance < nearest) {
				nearest = distance;
			}
		}
		return nearest;
	}

	private static double normalizeAngle(double angle) {
		double normalized = angle % (Math.PI * 2.0);
		return normalized < 0.0 ? normalized + Math.PI * 2.0 : normalized;
	}

	private static final class Placement {
		final int ring;
		final int chunkX;
		final int chunkZ;
		final double angle;
		final double radius;
		final int spread;

		Placement(int ring, int chunkX, int chunkZ, double angle, double radius, int spread) {
			this.ring = ring;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.angle = angle;
			this.radius = radius;
			this.spread = spread;
		}
	}
}
