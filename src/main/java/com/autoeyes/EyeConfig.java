package com.autoeyes;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public class EyeConfig {
	static final int DEFAULT_CONFIDENCE = 90;
	static final int MIN_CONFIDENCE = 40;
	static final int MAX_CONFIDENCE = 100;
	static final int DEFAULT_RESET_DISTANCE = 1000;
	static final int MIN_RESET_DISTANCE = 100;
	static final int MAX_RESET_DISTANCE = 5000;
	static final double DEFAULT_STANDARD_DEVIATION = 0.01;
	static final double MIN_STANDARD_DEVIATION = 0.002;
	static final double MAX_STANDARD_DEVIATION = 1.0;

	public int confidenceThreshold = DEFAULT_CONFIDENCE;
	public int resetDistance = DEFAULT_RESET_DISTANCE;
	public double standardDeviation = DEFAULT_STANDARD_DEVIATION;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static EyeConfig instance;

	public static EyeConfig get() {
		if (instance == null) {
			load();
		}
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("autoeyes.json");
	}

	public static void load() {
		EyeConfig loaded = null;
		Path path = path();
		if (Files.exists(path)) {
			try {
				loaded = GSON.fromJson(Files.readString(path), EyeConfig.class);
			} catch (Exception e) {
				AutoEyesClient.LOG.warn("Could not read config, using defaults", e);
			}
		}
		if (loaded == null) {
			loaded = new EyeConfig();
		}
		loaded.clamp();
		instance = loaded;
	}

	public static void save() {
		EyeConfig config = get();
		config.clamp();
		try {
			Files.createDirectories(path().getParent());
			Files.writeString(path(), GSON.toJson(config));
		} catch (Exception e) {
			AutoEyesClient.LOG.warn("Could not write config", e);
		}
	}

	private void clamp() {
		confidenceThreshold = Math.max(MIN_CONFIDENCE, Math.min(MAX_CONFIDENCE, confidenceThreshold));
		resetDistance = Math.max(MIN_RESET_DISTANCE, Math.min(MAX_RESET_DISTANCE, resetDistance));
		standardDeviation = Double.isFinite(standardDeviation)
				? Math.max(MIN_STANDARD_DEVIATION, Math.min(MAX_STANDARD_DEVIATION, standardDeviation))
				: DEFAULT_STANDARD_DEVIATION;
	}
}
