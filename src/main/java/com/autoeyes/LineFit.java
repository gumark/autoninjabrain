package com.autoeyes;

import java.util.List;

/**
 * Total-least-squares fit of the eye position samples. The eye flies in a straight
 * line towards its target, so the fitted line is the throw's bearing.
 */
public final class LineFit {
	public final double x;
	public final double z;
	public final double angle;
	public final double rmsResidual;
	public final double baseline;

	private LineFit(double x, double z, double angle, double rmsResidual, double baseline) {
		this.x = x;
		this.z = z;
		this.angle = angle;
		this.rmsResidual = rmsResidual;
		this.baseline = baseline;
	}

	/** Perpendicular distance from a point to the fitted line. */
	public double distanceTo(double px, double pz) {
		double dirX = -Math.sin(Math.toRadians(angle));
		double dirZ = Math.cos(Math.toRadians(angle));
		return Math.abs((px - x) * dirZ - (pz - z) * dirX);
	}

	/** Projects a point onto the fitted line, preserving its position along the line. */
	public double[] project(double px, double pz) {
		double dirX = -Math.sin(Math.toRadians(angle));
		double dirZ = Math.cos(Math.toRadians(angle));
		double offset = (px - x) * dirZ - (pz - z) * dirX;
		return new double[]{px - offset * dirZ, pz + offset * dirX};
	}

	/** Returns null when the samples cannot support a reliable line. */
	public static LineFit fit(List<double[]> samples) {
		int n = samples.size();
		if (n < 4) {
			return null;
		}
		double sumX = 0;
		double sumZ = 0;
		for (double[] p : samples) {
			if (!Double.isFinite(p[0]) || !Double.isFinite(p[1])) {
				return null;
			}
			sumX += p[0];
			sumZ += p[1];
		}
		double cx = sumX / n;
		double cz = sumZ / n;

		double sxx = 0;
		double szz = 0;
		double sxz = 0;
		for (double[] p : samples) {
			double dx = p[0] - cx;
			double dz = p[1] - cz;
			sxx += dx * dx;
			szz += dz * dz;
			sxz += dx * dz;
		}

		double theta = 0.5 * Math.atan2(2.0 * sxz, sxx - szz);
		double dirX = Math.cos(theta);
		double dirZ = Math.sin(theta);

		double[] first = samples.get(0);
		double[] last = samples.get(n - 1);
		double baseline = Math.hypot(last[0] - first[0], last[1] - first[1]);
		if (baseline == 0 || !Double.isFinite(baseline)) {
			return null;
		}
		if ((last[0] - first[0]) * dirX + (last[1] - first[1]) * dirZ < 0) {
			dirX = -dirX;
			dirZ = -dirZ;
		}

		double sumSq = 0;
		for (double[] p : samples) {
			double perpendicular = (p[0] - cx) * dirZ - (p[1] - cz) * dirX;
			sumSq += perpendicular * perpendicular;
		}
		double rms = Math.sqrt(sumSq / n);
		if (!Double.isFinite(rms)) {
			return null;
		}
		return new LineFit(cx, cz, Angles.bearingOf(dirX, dirZ), rms, baseline);
	}
}
