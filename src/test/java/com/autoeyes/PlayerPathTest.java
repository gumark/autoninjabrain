package com.autoeyes;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlayerPathTest {
	@Test
	void acceptsARayThroughARecentPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		assertTrue(path.startedHere(verticalRay(10)));
	}

	@Test
	void rejectsARayThatPassesBesideEveryPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		path.record(10.5, 24);
		assertFalse(path.startedHere(verticalRay(12)));
	}

	@Test
	void acceptsARayThroughAnyPositionAfterMovement() {
		PlayerPath path = new PlayerPath();
		for (int tick = 0; tick < 20; tick++) {
			path.record(10 + tick, 20 + 2.0 * tick);
		}
		// The last recorded position lies on a ray 48 blocks east and 38 north of the first.
		assertTrue(path.startedHere(verticalRay(29)));
	}

	@Test
	void estimatesLaunchFromTheValidPositionNearestFirstSeenPlayerPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		path.record(10, 24);
		path.record(10, 28);
		double[] start = path.findStart(verticalRay(10), 10, 27.5);
		assertNotNull(start);
		assertEquals(10, start[0]);
		assertEquals(28, start[1]);
	}

	@Test
	void forgetsPositionsOlderThanAnEyeFlight() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		for (int tick = 0; tick < 110; tick++) {
			path.record(100, 100);
		}
		assertFalse(path.startedHere(verticalRay(10)));
		assertTrue(path.startedHere(verticalRay(100)));
	}

	@Test
	void clearingDropsEveryRememberedPosition() {
		PlayerPath path = new PlayerPath();
		path.record(10, 20);
		path.clear();
		assertFalse(path.startedHere(verticalRay(10)));
	}

	/** A due-south ray at the given X, long enough to fit. */
	private static LineFit verticalRay(double x) {
		LineFit fit = LineFit.fit(List.of(
				new double[]{x, 20},
				new double[]{x, 23},
				new double[]{x, 26},
				new double[]{x, 29}));
		assertNotNull(fit);
		return fit;
	}
}
