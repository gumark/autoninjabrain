package com.autoeyes;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class EyeModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> {
			if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
				LocalPlayer player = Minecraft.getInstance().player;
				if (player != null) {
					ChatReporter.noClothConfig(player);
				}
				return parent;
			}
			return ClothScreen.build(parent);
		};
	}
}
