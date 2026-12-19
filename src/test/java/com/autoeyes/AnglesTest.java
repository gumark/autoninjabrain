package com.autoeyes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AnglesTest {
	@Test
	void compassNormalizesNegativeAndMultipleTurnHeadings() {
		assertEquals("west", Angles.compass(-90));
		assertEquals("north-west", Angles.compass(-45));
		assertEquals("north", Angles.compass(-720));
		assertEquals("east", Angles.compass(810));
	}

	@Test
	void bearingConversionMatchesCardinalDirections() {
		assertEquals(0, Angles.headingFromBearing(Angles.bearingOf(0, -1)), 1e-12);
		assertEquals(90, Angles.headingFromBearing(Angles.bearingOf(1, 0)), 1e-12);
		assertEquals(180, Angles.headingFromBearing(Angles.bearingOf(0, 1)), 1e-12);
		assertEquals(270, Angles.headingFromBearing(Angles.bearingOf(-1, 0)), 1e-12);
		assertEquals(2, Angles.difference(-179, 179), 1e-12);
		assertEquals(-180, Angles.difference(180, 0), 1e-12);
	}
}
