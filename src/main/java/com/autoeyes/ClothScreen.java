package com.autoeyes;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Cloth Config screen. Only loaded when Cloth Config is installed. */
public final class ClothScreen {
	private ClothScreen() {
	}

	public static Screen build(Screen parent) {
		EyeConfig config = EyeConfig.get();
		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Component.literal("Auto Eyes"));
		builder.setSavingRunnable(EyeConfig::save);

		ConfigEntryBuilder entries = builder.entryBuilder();
		ConfigCategory category = builder.getOrCreateCategory(Component.literal("Auto Eyes"));

		category.addEntry(entries
				.startIntSlider(Component.literal("Confidence threshold (%)"), config.confidenceThreshold,
						EyeConfig.MIN_CONFIDENCE, EyeConfig.MAX_CONFIDENCE)
				.setDefaultValue(EyeConfig.DEFAULT_CONFIDENCE)
				.setTooltip(Component.literal("Confidence needed for the final stronghold message."))
				.setSaveConsumer(value -> config.confidenceThreshold = value)
				.build());

		category.addEntry(entries
				.startIntSlider(Component.literal("Reset distance (blocks)"), config.resetDistance,
						EyeConfig.MIN_RESET_DISTANCE, EyeConfig.MAX_RESET_DISTANCE)
				.setDefaultValue(EyeConfig.DEFAULT_RESET_DISTANCE)
				.setTooltip(Component.literal("A throw farther than this from the last throw starts a new search."))
				.setSaveConsumer(value -> config.resetDistance = value)
				.build());

		category.addEntry(entries
				.startDoubleField(Component.literal("Bearing error (degrees)"), config.standardDeviation)
				.setDefaultValue(EyeConfig.DEFAULT_STANDARD_DEVIATION)
				.setMin(EyeConfig.MIN_STANDARD_DEVIATION)
				.setMax(EyeConfig.MAX_STANDARD_DEVIATION)
				.setTooltip(Component.literal("Measurement error used by the calculator. 0.05 fits automatic measuring."))
				.setSaveConsumer(value -> config.standardDeviation = value)
				.build());

		return builder.build();
	}
}
