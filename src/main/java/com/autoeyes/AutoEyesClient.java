package com.autoeyes;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AutoEyesClient implements ClientModInitializer {
	public static final String MOD_ID = "autoeyes";
	public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		EyeConfig.load();
		EyeSession session = new EyeSession();
		ClientTickEvents.END_CLIENT_TICK.register(session::tick);
		EyeCommands.register(session);
		LOG.info("Auto Eyes ready");
	}
}
