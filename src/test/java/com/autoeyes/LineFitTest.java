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
	void rejectsStationaryAndNonFiniteSamples() {
		assertNull(LineFit.fit(List.of(new double[]{1, 2}, new double[]{1, 2},
				new double[]{1, 2}, new double[]{1, 2})));
		assertNull(LineFit.fit(List.of(new double[]{0, 0}, new double[]{1, 1},
				new double[]{Double.NaN, 2}, new double[]{3, 3})));
		assertNull(LineFit.fit(List.of(new double[]{0, 0}, new double[]{1, 1},
				new double[]{2, 2}, new double[]{Double.POSITIVE_INFINITY, 3})));
	}
}
