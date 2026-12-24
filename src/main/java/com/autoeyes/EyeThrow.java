package com.autoeyes;

/** The fitted ray starts at x/z. The unprojected player position determines distances. */
public final class EyeThrow {
	public final double x;
	public final double z;
	public final double angle;
	public final double playerX;
	public final double playerZ;
	private final double minimumError;

	public EyeThrow(double x, double z, double angle, double playerX, double playerZ) {
		this(x, z, angle, playerX, playerZ, 0.0);
	}

	public EyeThrow(double x, double z, double angle, double playerX, double playerZ, double minimumError) {
		if (!Double.isFinite(minimumError) || minimumError < 0.0) {
			throw new IllegalArgumentException("Measurement error floor must be finite and nonnegative");
		}
		this.x = x;
		this.z = z;
		this.angle = angle;
		this.playerX = playerX;
		this.playerZ = playerZ;
		this.minimumError = minimumError;
	}

	public double sigma(double configured) {
		return Math.max(configured, minimumError);
	}

	public double heading() {
		return Angles.headingFromBearing(angle);
	}
}
