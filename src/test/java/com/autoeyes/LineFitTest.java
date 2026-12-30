package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LineFitTest {
	@Test
	void fitsNegativeCoordinatesAndPreservesTravelDirection() {
		List<double[]> samples = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			samples.add(new double[]{-1000 + i * 0.6, -2000 - i * 0.8});
		}
		LineFit fit = LineFit.fit(samples);
		assertNotNull(fit);
		assertEquals(0, Angles.difference(Angles.bearingOf(0.6, -0.8), fit.angle), 1e-9);
		assertEquals(7, fit.baseline, 1e-9);
		assertEquals(0, fit.rmsResidual, 1e-9);

		Collections.reverse(samples);
		LineFit reversed = LineFit.fit(samples);
		assertNotNull(reversed);
		assertEquals(180, Math.abs(Angles.difference(fit.angle, reversed.angle)), 1e-9);
	}

	@Test
	void fitsEveryBearingAroundTheCircle() {
		for (double bearing = -180; bearing < 180; bearing += 0.5) {
			double dirX = -Math.sin(Math.toRadians(bearing));
			double dirZ = Math.cos(Math.toRadians(bearing));
			List<double[]> samples = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				samples.add(new double[]{200 + dirX * i * 0.6, -50 + dirZ * i * 0.6});
			}
			LineFit fit = LineFit.fit(samples);
			assertNotNull(fit);
			assertEquals(0, Angles.difference(fit.angle, bearing), 1e-9);
			assertEquals(0, fit.rmsResidual, 1e-9);
		}
	}

	@Test
	void fitsDiagonalLineWhereAxisVariancesMatch() {
		List<double[]> samples = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			samples.add(new double[]{10 + i, 20 + i});
		}
		LineFit fit = LineFit.fit(samples);
		assertNotNull(fit);
		assertEquals(0, Angles.difference(fit.angle, Angles.bearingOf(1, 1)), 1e-9);
		assertEquals(0, fit.rmsResidual, 1e-9);
		assertEquals(Math.sqrt(2.0) * 5, fit.baseline, 1e-9);
	}

	@Test
	void measuresDistanceFromTheLineForBothSides() {
		List<double[]> samples = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			samples.add(new double[]{i, i});
		}
		LineFit fit = LineFit.fit(samples);
		assertNotNull(fit);
		assertEquals(0, fit.distanceTo(3, 3), 1e-9);
		assertEquals(Math.sqrt(2), fit.distanceTo(1, 3), 1e-9);
		assertEquals(Math.sqrt(2), fit.distanceTo(3, 1), 1e-9);
		assertEquals(0, fit.distanceTo(-5, -5), 1e-9);
	}

	@Test
	void projectsPointsOntoTheLine() {
		LineFit fit = LineFit.fit(List.of(new double[]{0, 0}, new double[]{1, 1},
				new double[]{2, 2}, new double[]{3, 3}));
		assertNotNull(fit);
		double[] projected = fit.project(1, 3);
		assertEquals(2, projected[0], 1e-9);
		assertEquals(2, projected[1], 1e-9);
		assertEquals(0, fit.distanceTo(projected[0], projected[1]), 1e-9);
	}

	@Test
	void cleanTwelveBlockFlightStaysWithinDefaultBearingError() {
		List<double[]> samples = samplesAlong(37, evenlySpaced(12, 12), 0, true);
		LineFit fit = LineFit.fit(samples);
		assertNotNull(fit);
		double floor = fit.minimumError(samples);
		assertTrue(Double.isFinite(floor));
		assertTrue(floor > 0.0);
		assertTrue(floor < EyeConfig.DEFAULT_STANDARD_DEVIATION,
				"A clean full flight should not weaken the default setting: " + floor);
	}

	@Test
	void closeHalfBlockFlightRemainsFiniteWithAWiderFloor() {
		List<double[]> full = samplesAlong(37, evenlySpaced(12, 12), 0, true);
		List<double[]> close = samplesAlong(37, evenlySpaced(0.5, 12), 0, true);
		LineFit fullFit = LineFit.fit(full);
		LineFit closeFit = LineFit.fit(close);
		assertNotNull(fullFit);
		assertNotNull(closeFit);
		double fullFloor = fullFit.minimumError(full);
		double closeFloor = closeFit.minimumError(close);
		assertTrue(Double.isFinite(closeFloor));
		assertTrue(closeFloor > EyeConfig.DEFAULT_STANDARD_DEVIATION);
		assertTrue(closeFloor < 0.25, "Half-block floor should stay modest: " + closeFloor);
		assertTrue(closeFloor > fullFloor);
	}

	@Test
	void rejectsTrackShorterThanAUsefulBaseline() {
		List<double[]> samples = samplesAlong(37, evenlySpaced(0.05, 6), 0, true);
		LineFit fit = LineFit.fit(samples);
		assertNotNull(fit);
		assertTrue(Double.isInfinite(fit.minimumError(samples)));
	}

	@Test
	void exactSpawnAnchorImprovesAShortQuantizedFit() {
		double bearing = 37.0;
		double dirX = -Math.sin(Math.toRadians(bearing));
		double dirZ = Math.cos(Math.toRadians(bearing));
		List<double[]> samples = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			double along = i / 7.0;
			samples.add(new double[]{
					Math.round(dirX * along * 4096.0) / 4096.0,
					Math.round(dirZ * along * 4096.0) / 4096.0});
		}
		samples.set(0, new double[]{0.0, 0.0});
		LineFit free = LineFit.fit(samples);
		LineFit anchored = LineFit.fit(samples, 0.0, 0.0);
		assertNotNull(free);
		assertNotNull(anchored);
		double freeError = Math.abs(Angles.difference(free.angle, bearing));
		double anchoredError = Math.abs(Angles.difference(anchored.angle, bearing));
		assertTrue(anchoredError < freeError * 0.25,
				"An exact spawn point should anchor the fit: " + anchoredError + " vs " + freeError);
		assertEquals(0.0, anchored.x, 0.0);
		assertEquals(0.0, anchored.z, 0.0);
	}

	@Test
	void allowsSmallOvershootButRejectsASubstantialReversal() {
		List<double[]> slight = samplesAlong(37, new double[]{0, 2, 4, 6, 6.2, 6.0}, 0, false);
		List<double[]> reversed = samplesAlong(37, new double[]{0, 2, 4, 6, 7, 6.4}, 0, false);
		LineFit slightFit = LineFit.fit(slight);
		LineFit reversedFit = LineFit.fit(reversed);
		assertNotNull(slightFit);
		assertNotNull(reversedFit);
		assertTrue(Double.isFinite(slightFit.minimumError(slight)));
		assertTrue(Double.isInfinite(reversedFit.minimumError(reversed)));
	}

	@Test
	void residualNoiseRaisesFloorUntilTrackIsRejected() {
		double[] along = evenlySpaced(12, 12);
		double previous = Double.NEGATIVE_INFINITY;
		for (double residual : new double[]{0.0, 0.001, 0.01, 0.05}) {
			List<double[]> samples = samplesAlong(37, along, residual, false);
			LineFit fit = LineFit.fit(samples);
			assertNotNull(fit);
			double floor = fit.minimumError(samples);
			assertTrue(Double.isFinite(floor));
			assertTrue(floor > previous, "Residual " + residual + " floor " + floor);
			previous = floor;
		}
		List<double[]> noisy = samplesAlong(37, along, 0.2, false);
		LineFit noisyFit = LineFit.fit(noisy);
		assertNotNull(noisyFit);
		assertTrue(Double.isInfinite(noisyFit.minimumError(noisy)));
	}

	@Test
	void sparseClumpedOrDuplicatedSamplesWidenOrRejectTheFloor() {
		List<double[]> even = samplesAlong(37, evenlySpaced(12, 12), 0, true);
		List<double[]> gapped = samplesAlong(37, new double[]{0, 1, 2, 3, 9, 10, 11, 12}, 0, true);
		List<double[]> clumped = samplesAlong(37, new double[]{0, 0.01, 0.02, 0.03, 0.04, 0.05, 12}, 0, true);
		LineFit evenFit = LineFit.fit(even);
		LineFit gappedFit = LineFit.fit(gapped);
		LineFit clumpedFit = LineFit.fit(clumped);
		assertNotNull(evenFit);
		assertNotNull(gappedFit);
		assertNotNull(clumpedFit);
		double evenFloor = evenFit.minimumError(even);
		assertTrue(gappedFit.minimumError(gapped) > evenFloor);
		assertTrue(clumpedFit.minimumError(clumped) > evenFloor);

		List<double[]> clusters = samplesAlong(37, new double[]{0, 0, 0, 0, 12, 12, 12, 12}, 0, false);
		LineFit clusterFit = LineFit.fit(clusters);
		assertNotNull(clusterFit);
		assertTrue(Double.isInfinite(clusterFit.minimumError(clusters)));
		assertTrue(Double.isInfinite(evenFit.minimumError(even.subList(0, 8))),
				"Samples that do not match the fitted baseline must be rejected");
	}

	@Test
	void floorIsInvariantToRotationTranslationAndReversal() {
		double[] along = evenlySpaced(12, 12);
		List<double[]> original = samplesAlong(37, along, 0, false);
		List<double[]> moved = samplesAlong(37 + 123.4, along, 0, false);
		for (double[] point : moved) {
			point[0] -= 324.125;
			point[1] += 731.5;
		}
		LineFit originalFit = LineFit.fit(original);
		LineFit movedFit = LineFit.fit(moved);
		assertNotNull(originalFit);
		assertNotNull(movedFit);
		double originalFloor = originalFit.minimumError(original);
		assertEquals(originalFloor, movedFit.minimumError(moved), 1e-9);

		List<double[]> reversed = new ArrayList<>(original);
		Collections.reverse(reversed);
		LineFit reversedFit = LineFit.fit(reversed);
		assertNotNull(reversedFit);
		assertEquals(originalFloor, reversedFit.minimumError(reversed), 1e-9);
	}

	@Test
	void invalidSampleListsAreRejected() {
		List<double[]> samples = samplesAlong(37, evenlySpaced(12, 12), 0, false);
		LineFit fit = LineFit.fit(samples);
		assertNotNull(fit);
		assertTrue(Double.isInfinite(fit.minimumError(null)));
		assertTrue(Double.isInfinite(fit.minimumError(samples.subList(0, 3))));
		List<double[]> nonFinite = new ArrayList<>(samples);
		nonFinite.set(2, new double[]{samples.get(2)[0], Double.NaN});
		assertTrue(Double.isInfinite(fit.minimumError(nonFinite)));
		List<double[]> nullPoint = new ArrayList<>(samples);
		nullPoint.set(1, null);
		assertTrue(Double.isInfinite(fit.minimumError(nullPoint)));
		List<double[]> malformed = new ArrayList<>(samples);
		malformed.set(0, new double[]{0.0});
		assertTrue(Double.isInfinite(fit.minimumError(malformed)));
	}

	private static double[] evenlySpaced(double baseline, int count) {
		double[] along = new double[count];
		for (int i = 0; i < count; i++) {
			along[i] = baseline * i / (count - 1);
		}
		return along;
	}

	private static List<double[]> samplesAlong(double bearing, double[] along, double residual, boolean quantize) {
		double dirX = -Math.sin(Math.toRadians(bearing));
		double dirZ = Math.cos(Math.toRadians(bearing));
		List<double[]> samples = new ArrayList<>();
		for (int i = 0; i < along.length; i++) {
			double perpendicular = residual * ((i & 1) == 0 ? 1.0 : -1.0);
			double px = 10.0 + dirX * along[i] - dirZ * perpendicular;
			double pz = -20.0 + dirZ * along[i] + dirX * perpendicular;
			if (quantize) {
				px = Math.round(px * 4096.0) / 4096.0;
				pz = Math.round(pz * 4096.0) / 4096.0;
			}
			samples.add(new double[]{px, pz});
		}
		return samples;
	}

	@Test
	void rejectsStationaryAndNonFiniteSamples() {
		assertNull(LineFit.fit(null));
		List<double[]> malformed = new ArrayList<>(List.of(new double[]{0, 0}, new double[]{1, 1},
				new double[]{2, 2}, new double[]{3, 3}, new double[]{4, 4}));
		malformed.set(2, null);
		assertNull(LineFit.fit(malformed));
		assertNull(LineFit.fit(List.of(new double[]{1, 2}, new double[]{1, 2},
				new double[]{1, 2}, new double[]{1, 2})));
		assertNull(LineFit.fit(List.of(new double[]{0, 0}, new double[]{1, 1},
				new double[]{Double.NaN, 2}, new double[]{3, 3})));
		assertNull(LineFit.fit(List.of(new double[]{0, 0}, new double[]{1, 1},
				new double[]{2, 2}, new double[]{Double.POSITIVE_INFINITY, 3})));
	}
}
