package com.autoeyes;

import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.List;
import java.util.Locale;

/** Builds every chat line. Colours show confidence: green, yellow, red. */
public final class ChatReporter {
	private ChatReporter() {
	}

	private static MutableComponent prefix() {
		return Component.literal("[Auto Eyes] ").withStyle(ChatFormatting.GOLD);
	}

	private static void send(LocalPlayer player, Component message) {
		player.sendSystemMessage(message);
	}

	private static MutableComponent text(String value, ChatFormatting colour) {
		return Component.literal(value).withStyle(colour);
	}

	private static MutableComponent coords(int x, int z) {
		Style style = Style.EMPTY.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.CopyToClipboard(x + " " + z))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to copy coordinates")));
		return Component.literal(x + ", " + z).withStyle(style);
	}

	private static ChatFormatting confidenceColour(double probability) {
		double percent = probability * 100.0;
		int threshold = EyeConfig.get().confidenceThreshold;
		if (percent >= threshold) {
			return ChatFormatting.GREEN;
		}
		return percent >= threshold * 0.5 ? ChatFormatting.YELLOW : ChatFormatting.RED;
	}

	private static String percent(double probability) {
		return String.format(Locale.ROOT, "%.1f%%", probability * 100.0);
	}

	private static void measured(LocalPlayer player, int throwNumber, EyeThrow eyeThrow) {
		double heading = eyeThrow.heading();
		send(player, prefix()
				.append(text("Throw " + throwNumber + " measured: bearing ", ChatFormatting.GRAY))
				.append(text(String.format(Locale.ROOT, "%.3f", heading) + "\u00b0 ("
						+ Angles.compass(heading) + ")", ChatFormatting.WHITE)));
	}

	public static void firstThrow(LocalPlayer player, EyeThrow eyeThrow, StrongholdSolver.Result result) {
		measured(player, 1, eyeThrow);
		send(player, prefix().append(text("Likely strongholds along this ray (Overworld):", ChatFormatting.GRAY)));
		List<StrongholdSolver.Candidate> candidates = result.candidates;
		for (int i = 0; i < candidates.size(); i++) {
			StrongholdSolver.Candidate candidate = candidates.get(i);
			send(player, Component.literal("  " + (i + 1) + ") ").withStyle(ChatFormatting.DARK_GRAY)
					.append(coords(candidate.x(), candidate.z()))
					.append(text("  " + percent(candidate.probability), confidenceColour(candidate.probability))));
		}
	}

	public static void laterThrow(LocalPlayer player, int throwNumber, EyeThrow eyeThrow,
			StrongholdSolver.Result result) {
		measured(player, throwNumber, eyeThrow);
		StrongholdSolver.Candidate best = result.best;
		double dx = best.x() - player.getX();
		double dz = best.z() - player.getZ();
		send(player, prefix()
				.append(text("Best guess: ", ChatFormatting.GRAY))
				.append(coords(best.x(), best.z()))
				.append(text(" (Nether: ", ChatFormatting.GRAY))
				.append(coords(best.netherX(), best.netherZ()))
				.append(text(")  ", ChatFormatting.GRAY))
				.append(text(percent(best.probability) + " confident", confidenceColour(best.probability)))
				.append(text(", " + Math.round(Math.hypot(dx, dz)) + " blocks to the "
						+ Angles.compass(Angles.headingOf(dx, dz)), ChatFormatting.GRAY)));
	}

	public static void finalMessage(LocalPlayer player, StrongholdSolver.Candidate best) {
		send(player, prefix()
				.append(text("Stronghold at ", ChatFormatting.GRAY))
				.append(coords(best.x(), best.z()))
				.append(text(" (Nether: ", ChatFormatting.GRAY))
				.append(coords(best.netherX(), best.netherZ()))
				.append(text("), ", ChatFormatting.GRAY))
				.append(text(percent(best.probability) + " confident", ChatFormatting.GREEN)));
	}

	public static void suggestNextThrow(LocalPlayer player, ThrowGuidance destination) {
		double dx = destination.x() - player.getX();
		double dz = destination.z() - player.getZ();
		long distance = Math.round(Math.hypot(dx, dz));
		MutableComponent message = prefix().append(text("Throw again near ", ChatFormatting.YELLOW))
				.append(coords(destination.x(), destination.z()));
		if (distance > 0) {
			message.append(text(" (" + distance + " blocks " + Angles.compass(Angles.headingOf(dx, dz))
					+ ")", ChatFormatting.WHITE));
		}
		send(player, message);
	}

	public static void conflictingThrow(LocalPlayer player) {
		send(player, prefix().append(text("That eye disagrees with earlier throws. Kept the previous search. "
				+ "Move sideways and throw again to check for a different stronghold.", ChatFormatting.YELLOW)));
	}

	public static void switchedTarget(LocalPlayer player) {
		send(player, prefix().append(text("The last two eyes point to a different stronghold. "
				+ "Started a new search with those throws.", ChatFormatting.YELLOW)));
	}

	public static void undoGuess(LocalPlayer player, StrongholdSolver.Candidate best) {
		send(player, prefix()
				.append(text("Best guess now ", ChatFormatting.GRAY))
				.append(coords(best.x(), best.z()))
				.append(text(" (Nether: ", ChatFormatting.GRAY))
				.append(coords(best.netherX(), best.netherZ()))
				.append(text(") at ", ChatFormatting.GRAY))
				.append(text(percent(best.probability), confidenceColour(best.probability)))
				.append(text(".", ChatFormatting.GRAY)));
	}

	public static void unreliableThrow(LocalPlayer player, int samples) {
		send(player, prefix().append(text("That eye could not be measured reliably (" + samples
				+ " distinct positions). Try another throw.", ChatFormatting.RED)));
	}

	public static void noCandidates(LocalPlayer player) {
		send(player, prefix().append(text("No stronghold candidates on this bearing.", ChatFormatting.RED)));
	}

	static void searchFailed(LocalPlayer player) {
		send(player, prefix().append(text("Could not update the prediction. Check the client log.", ChatFormatting.RED)));
	}

	static void queueFull(LocalPlayer player) {
		send(player, prefix().append(text("Search busy. Request skipped; try again shortly.", ChatFormatting.YELLOW)));
	}

	static void historyFull(LocalPlayer player) {
		send(player, prefix().append(text("Throw not added: history full. Use /eyes undo or /eyes reset.",
				ChatFormatting.YELLOW)));
	}

	public static void arrived(LocalPlayer player) {
		send(player, prefix().append(text("You are in the predicted stronghold chunk. Measurements reset.",
				ChatFormatting.GREEN)));
	}

	public static void newSearch(LocalPlayer player, double distance) {
		send(player, prefix().append(text("New search: that throw was " + Math.round(distance)
				+ " blocks from the last one. Measurements reset.", ChatFormatting.YELLOW)));
	}

	public static void resetDone(LocalPlayer player, int count) {
		send(player, prefix().append(text("Reset. Cleared " + throwCount(count) + ".", ChatFormatting.GRAY)));
	}

	public static void undoDone(LocalPlayer player, int remaining) {
		send(player, prefix().append(text("Removed the last throw. " + throwCount(remaining)
				+ " left.", ChatFormatting.GRAY)));
	}

	private static String throwCount(int count) {
		return count + (count == 1 ? " throw" : " throws");
	}

	public static void nothingToUndo(LocalPlayer player) {
		send(player, prefix().append(text("There is no throw to remove.", ChatFormatting.RED)));
	}

	public static void noClothConfig(LocalPlayer player) {
		send(player, prefix().append(text("The config screen needs Cloth Config.", ChatFormatting.RED)));
	}
}
