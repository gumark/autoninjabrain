package com.autoeyes;

import java.util.Arrays;
import java.util.List;

/**
 * Total-least-squares fit of the eye position samples. The eye flies in a straight
 * line towards its target, so the fitted line is the throw's bearing.
 */
public final class LineFit {
	/** Position packets encode each coordinate in 1/4096-block steps. */
	private static final double PACKET_RESOLUTION = 1.0 / 4096.0;
	/** Minimum horizontal distance between distinct observations, in blocks. */
	static final double MIN_SAMPLE_SEPARATION = 0.004;
	/** Shortest flight worth treating as a bearing measurement. */
	private static final double MIN_TRACK_LENGTH = 0.1;
	/** Allow vanilla's small overshoot and settling, not a substantial reversal. */
	private static final double MAX_BACKTRACK = 0.5;
	/**
	 * Keep the former one-degree reliability limit: a noisier fit or a wider
	 * floor is too weak to report as a measurement.
	 */
	private static final double MAX_FIT_ERROR_DEGREES = 1.0;
	/** Conservative allowance for quantisation and residual slope error. */
	private static final double QUANTIZATION_SCALE = 3.0;
	private static final double RESIDUAL_SCALE = 3.0;
	private static final double GAP_WEIGHT = 0.5;
	private static final double MISSING_BIN_WEIGHT = 0.5;
	private static final int DISTRIBUTION_BINS = 4;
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

	/**
	 * Conservative bearing-uncertainty floor in degrees for these samples. The
	 * floor combines packet quantisation over the measured baseline, angular fit
	 * residual over the effective lever arm, and penalties for sparse or clumped
	 * observations. Returns positive infinity when the track is too short, too
	 * noisy, or malformed to support a reliable bearing.
	 */
	public double minimumError(List<double[]> samples) {
		if (samples == null || samples.size() < 4
				|| !Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(angle)
				|| !Double.isFinite(rmsResidual) || !Double.isFinite(baseline)
				|| rmsResidual < 0.0 || baseline <= 0.0) {
			return Double.POSITIVE_INFINITY;
		}
		double dirX = -Math.sin(Math.toRadians(angle));
		double dirZ = Math.cos(Math.toRadians(angle));
		double[] along = new double[samples.size()];
		double furthest = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < samples.size(); i++) {
			double[] point = samples.get(i);
			if (point == null || point.length < 2
					|| !Double.isFinite(point[0]) || !Double.isFinite(point[1])) {
				return Double.POSITIVE_INFINITY;
			}
			along[i] = (point[0] - x) * dirX + (point[1] - z) * dirZ;
			if (furthest - along[i] > MAX_BACKTRACK) {
				return Double.POSITIVE_INFINITY;
			}
			furthest = Math.max(furthest, along[i]);
		}
		// Reject a partial list with a different baseline.
		double[] first = samples.get(0);
		double[] last = samples.get(samples.size() - 1);
		double sampleBaseline = Math.hypot(last[0] - first[0], last[1] - first[1]);
		if (Math.abs(sampleBaseline - baseline) > 1e-6 * Math.max(1.0, baseline)) {
			return Double.POSITIVE_INFINITY;
		}
		Arrays.sort(along);
		int count = 0;
		for (double position : along) {
			if (count == 0 || position - along[count - 1] >= MIN_SAMPLE_SEPARATION) {
				along[count++] = position;
			}
		}
		if (count < 4) {
			return Double.POSITIVE_INFINITY;
		}
		double span = along[count - 1] - along[0];
		if (!(span > 0.0) || !Double.isFinite(span)
				|| baseline < MIN_TRACK_LENGTH || span < MIN_TRACK_LENGTH) {
			return Double.POSITIVE_INFINITY;
		}

		double maxGap = 0.0;
		double sum = 0.0;
		for (int i = 0; i < count; i++) {
			if (i > 0) {
				maxGap = Math.max(maxGap, along[i] - along[i - 1]);
			}
			sum += along[i];
		}
		double mean = sum / count;
		double leverSq = 0.0;
		for (int i = 0; i < count; i++) {
			double offset = along[i] - mean;
			leverSq += offset * offset;
		}
		double lever = Math.sqrt(leverSq);
		if (!(lever > 0.0) || !Double.isFinite(lever)) {
			return Double.POSITIVE_INFINITY;
		}
		if (Math.toDegrees(Math.atan2(rmsResidual, baseline)) > MAX_FIT_ERROR_DEGREES) {
			return Double.POSITIVE_INFINITY;
		}
		double residualAngle = Math.toDegrees(Math.atan2(RESIDUAL_SCALE * rmsResidual, lever));

		int[] bins = new int[DISTRIBUTION_BINS];
		for (int i = 0; i < count; i++) {
			int bin = (int) Math.floor((along[i] - along[0]) / span * DISTRIBUTION_BINS);
			bins[Math.max(0, Math.min(DISTRIBUTION_BINS - 1, bin))]++;
		}
		int occupied = 0;
		for (int binCount : bins) {
			if (binCount > 0) {
				occupied++;
			}
		}
		double missing = 1.0 - (double) occupied / DISTRIBUTION_BINS;
		double gapRatio = maxGap / span;
		double smallSample = Math.sqrt((double) count / (count - 2));
		double distribution = smallSample
				* (1.0 + GAP_WEIGHT * gapRatio)
				* (1.0 + MISSING_BIN_WEIGHT * missing);
		double quantizationAngle = Math.toDegrees(Math.atan2(QUANTIZATION_SCALE * PACKET_RESOLUTION, baseline));
		double errorFloor = Math.hypot(quantizationAngle, residualAngle) * distribution;
		if (!Double.isFinite(errorFloor) || errorFloor > MAX_FIT_ERROR_DEGREES) {
			return Double.POSITIVE_INFINITY;
		}
		return errorFloor;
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
		return fit(samples, Double.NaN, Double.NaN);
	}

	/** Constrain TLS to the full-precision spawn only when it matches the captured use exactly. */
	static LineFit fit(List<double[]> samples, double useX, double useZ) {
		if (samples == null || samples.size() < 4) {
			return null;
		}
		int n = samples.size();
		double[] first = samples.getFirst();
		double sumX = 0;
		double sumZ = 0;
		for (double[] p : samples) {
			if (p == null || p.length < 2 || !Double.isFinite(p[0]) || !Double.isFinite(p[1])) {
				return null;
			}
			sumX += p[0] - first[0];
			sumZ += p[1] - first[1];
		}
		boolean fixed = first[0] == useX && first[1] == useZ;
		double cx = fixed ? useX : first[0] + sumX / n;
		double cz = fixed ? useZ : first[1] + sumZ / n;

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
