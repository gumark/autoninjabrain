package com.autoeyes;

/** One measured eye of ender throw. x/z is the estimated player position at launch. */
public final class EyeThrow {
	public final double x;
	public final double z;
	public final double angle;
	public final double playerX;
	public final double playerZ;

	public EyeThrow(double x, double z, double angle, double playerX, double playerZ) {
		this.x = x;
		this.z = z;
		this.angle = angle;
		this.playerX = playerX;
		this.playerZ = playerZ;
	}

	public double heading() {
		return Angles.headingFromBearing(angle);
	}
}
