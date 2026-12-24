package com.autoeyes;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AutoEyesClient implements ClientModInitializer {
	public static final String MOD_ID = "autoeyes";
	public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		EyeConfig.load();
		EyeSession session = new EyeSession();
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level instanceof ClientLevel clientLevel && level.dimension().equals(Level.OVERWORLD)
					&& player == Minecraft.getInstance().player && !player.isSpectator()) {
				ItemStack stack = player.getItemInHand(hand);
				if (stack.getItem() == Items.ENDER_EYE && !player.getCooldowns().isOnCooldown(stack)
						&& !aimingAtPortalFrame(clientLevel, Minecraft.getInstance().hitResult)) {
					session.usedEye(clientLevel, player.getX(), player.getZ());
				}
			}
			return InteractionResult.PASS;
		});
		ClientTickEvents.END_CLIENT_TICK.register(session::tick);
		EyeCommands.register(session);
		LOG.info("Auto Eyes ready");
	}

	private static boolean aimingAtPortalFrame(ClientLevel level, HitResult hit) {
		return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
				&& level.getBlockState(block.getBlockPos()).is(Blocks.END_PORTAL_FRAME);
	}
}
