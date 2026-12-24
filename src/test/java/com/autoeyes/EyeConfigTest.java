package com.autoeyes;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class EyeConfigTest {
	@Test
	void replacesNonFiniteBearingErrorsWithTheDefault() throws Exception {
		for (String value : new String[]{"NaN", "Infinity", "-Infinity"}) {
			EyeConfig config = new Gson().fromJson("{\"standardDeviation\":\"" + value + "\"}",
					EyeConfig.class);
			clamp(config);
			assertEquals(EyeConfig.DEFAULT_STANDARD_DEVIATION, config.standardDeviation, 1e-12);
		}
	}

	@Test
	void defaultsToOneHundredthOfADegreeWithoutOverridingSavedSettings() throws Exception {
		Gson gson = new Gson();
		EyeConfig fresh = gson.fromJson("{}", EyeConfig.class);
		EyeConfig saved = gson.fromJson("{\"standardDeviation\":0.05}", EyeConfig.class);
		clamp(fresh);
		clamp(saved);
		assertEquals(0.01, fresh.standardDeviation, 1e-12);
		assertEquals(0.05, saved.standardDeviation, 1e-12);
	}

	@Test
	void clampsFiniteOutOfRangeSettings() throws Exception {
		EyeConfig config = new EyeConfig();
		config.confidenceThreshold = -1;
		config.resetDistance = Integer.MAX_VALUE;
		config.standardDeviation = -5;
		clamp(config);
		assertEquals(40, config.confidenceThreshold);
		assertEquals(5000, config.resetDistance);
		assertEquals(0.002, config.standardDeviation, 1e-12);
	}

	private static void clamp(EyeConfig config) throws Exception {
		Method clamp = EyeConfig.class.getDeclaredMethod("clamp");
		clamp.setAccessible(true);
		clamp.invoke(config);
	}
}
