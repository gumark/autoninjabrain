package com.autoeyes;

/**
 * Angles follow Ninjabrain Bot's convention: angle = -atan2(dx, dz) in degrees,
 * so south is 0. Chat output uses compass headings: 0 = north, 90 = east.
 */
public final class Angles {
	private static final String[] COMPASS = {"north", "north-east", "east", "south-east", "south",
			"south-west", "west", "north-west"};

	private Angles() {
	}

	/** Wrapped difference a - b, in [-180, 180). */
	public static double difference(double a, double b) {
		double d = a - b;
		if (Math.abs(a) > 180.0 || Math.abs(b) > 180.0) {
			d = (a % 360.0 - b % 360.0) % 360.0;
		}
		if (d >= 180.0) {
			d -= 360.0;
		}
		if (d < -180.0) {
			d += 360.0;
		}
		return d;
	}

	public static double bearingOf(double dx, double dz) {
		return Math.toDegrees(-Math.atan2(dx, dz));
	}

	/** Compass heading of a direction vector, 0 = north, 90 = east. */
	public static double headingOf(double dx, double dz) {
		if (dx == 0 && dz == 0) {
			return 0;
		}
		double h = Math.toDegrees(Math.atan2(dx, -dz)) % 360.0;
		return h < 0 ? h + 360.0 : h;
	}

	public static double headingFromBearing(double bearing) {
		return difference(bearing, 0.0) + 180.0;
	}

	public static String compass(double heading) {
		double normalized = (heading % 360.0 + 360.0) % 360.0;
		int index = (int) Math.floor((normalized + 22.5) / 45.0) % 8;
		return COMPASS[index];
	}
}
