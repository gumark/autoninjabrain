package com.autoeyes;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;

/** Client-side Auto Eyes commands. */
public final class EyeCommands {
	private static boolean configRequested;

	private EyeCommands() {
	}

	public static void register(EyeSession session) {
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			if (configRequested) {
				configRequested = false;
				if (minecraft.player != null && minecraft.level != null) {
					Screen parent = minecraft.gui.screen();
					minecraft.setScreenAndShow(ClothScreen.build(parent instanceof ChatScreen ? null : parent));
				}
			}
		});
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> {
			dispatcher.register(ClientCommands.literal("eyes")
					.then(ClientCommands.literal("reset").executes(context -> {
						LocalPlayer player = Minecraft.getInstance().player;
						if (player != null) {
							session.reset(player);
						}
						return 1;
					}))
					.then(ClientCommands.literal("undo").executes(context -> {
						LocalPlayer player = Minecraft.getInstance().player;
						if (player != null) {
							session.undo(player);
						}
						return 1;
					}))
					.then(ClientCommands.literal("config").executes(context -> {
						Minecraft minecraft = Minecraft.getInstance();
						if (FabricLoader.getInstance().isModLoaded("cloth-config")) {
							// ChatScreen closes after command execution; open settings after it has finished.
							configRequested = true;
						} else if (minecraft.player != null) {
							ChatReporter.noClothConfig(minecraft.player);
						}
						return 1;
					})));
		});
	}
}
