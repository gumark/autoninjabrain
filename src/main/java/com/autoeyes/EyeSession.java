package com.autoeyes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Tracks thrown eyes of ender and turns them into measurements. */
public class EyeSession {
	/** Largest fit error, in degrees, before the throw is called unreliable. */
	private static final double MAX_FIT_ERROR_DEGREES = 1.0;
	private static final double MAX_SEPARATION_DISTANCE = 600.0;

	private final List<EyeThrow> throwsList = new ArrayList<>();
	private final EyeTracker tracker = new EyeTracker();
	private final PlayerPath playerPath = new PlayerPath();
	private final Set<ResourceKey<Level>> warnedDimensions = new HashSet<>();

	private ClientLevel lastLevel;
	private StrongholdSolver.Candidate best;
	private boolean finalPrinted;

	public void tick(Minecraft minecraft) {
		ClientLevel level = minecraft.level;
		LocalPlayer player = minecraft.player;
		if (level == null || player == null) {
			clearThrows();
			tracker.clear();
			playerPath.clear();
			warnedDimensions.clear();
			lastLevel = null;
			return;
		}

		ResourceKey<Level> dimension = level.dimension();
		if (level != lastLevel) {
			clearThrows();
			tracker.clear();
			playerPath.clear();
			lastLevel = level;
		}
		if (!dimension.equals(Level.OVERWORLD)) {
			if (warnedDimensions.add(dimension)) {
				ChatReporter.otherDimension(player, dimension.identifier().getPath().replace('_', ' '));
			}
			return;
		}

		scan(level, player);
		checkArrival(player);
	}

	private void scan(ClientLevel level, LocalPlayer player) {
		tracker.beginTick();
		double playerX = player.getX();
		double playerZ = player.getZ();
		playerPath.record(playerX, playerZ);
		// An eye entity does not say who threw it, so measure every eye and keep the
		// rays that pass through a position this player recently stood at (see finish).
		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof EyeOfEnder eye)) {
				continue;
			}
			tracker.observe(eye.getUUID(), eye.getX(), eye.getZ(), playerX, playerZ);
		}

		for (EyeTracker.Measurement measurement : tracker.endTick()) {
			finish(player, measurement);
		}
	}

	private void finish(LocalPlayer player, EyeTracker.Measurement trackedEye) {
		LineFit fit = LineFit.fit(trackedEye.samples);
		if (fit == null) {
			return;
		}
		EyeThrow eyeThrow = anchoredThrow(fit, trackedEye, playerPath);
		if (eyeThrow == null) {
			return;
		}
		double error = Math.toDegrees(Math.atan2(fit.rmsResidual, fit.baseline));
		if (error > MAX_FIT_ERROR_DEGREES) {
			ChatReporter.unreliableThrow(player, trackedEye.samples.size());
			return;
		}
		report(player, eyeThrow);
	}

	/** Anchors the validated launch candidate on the fitted ray so its origin agrees with the bearing. */
	static EyeThrow anchoredThrow(LineFit fit, EyeTracker.Measurement trackedEye, PlayerPath playerPath) {
		double[] start = playerPath.findStart(fit, trackedEye.playerX, trackedEye.playerZ);
		if (start == null) {
			return null;
		}
		double[] origin = fit.project(start[0], start[1]);
		return new EyeThrow(origin[0], origin[1], fit.angle, origin[0], origin[1]);
	}

	private void report(LocalPlayer player, EyeThrow eyeThrow) {
		EyeConfig config = EyeConfig.get();
		if (!throwsList.isEmpty()) {
			EyeThrow last = throwsList.get(throwsList.size() - 1);
			double moved = Math.hypot(eyeThrow.playerX - last.playerX, eyeThrow.playerZ - last.playerZ);
			if (moved > config.resetDistance) {
				clearMeasurements();
				ChatReporter.newSearch(player, moved);
			}
		}
		throwsList.add(eyeThrow);
		best = null;

		StrongholdSolver.Result result = StrongholdSolver.solve(throwsList, config.standardDeviation);
		if (result == null) {
			finalPrinted = false;
			ChatReporter.noCandidates(player);
			return;
		}
		best = result.best;
		if (throwsList.size() == 1) {
			ChatReporter.firstThrow(player, eyeThrow, result);
		} else {
			ChatReporter.laterThrow(player, throwsList.size(), eyeThrow, result);
		}

		if (best.probability * 100.0 >= config.confidenceThreshold) {
			if (!finalPrinted) {
				ChatReporter.finalMessage(player, best);
				finalPrinted = true;
			}
		} else if (!finalPrinted) {
			suggestNextThrow(player, result, eyeThrow, config.standardDeviation);
		}
	}

	/** Tells the player which way to move so the next throw splits the top two chunks. */
	private void suggestNextThrow(LocalPlayer player, StrongholdSolver.Result result, EyeThrow last, double sigma) {
		if (result.candidates.size() < 2) {
			return;
		}
		StrongholdSolver.Candidate first = result.candidates.get(0);
		StrongholdSolver.Candidate second = result.candidates.get(1);
		double radians = Math.toRadians(last.angle);
		double dirX = -Math.sin(radians);
		double dirZ = Math.cos(radians);
		double needed = Math.max(0.05, 8.0 * sigma);
		double left = separationDistance(last, first, second, dirZ, -dirX, needed);
		double right = separationDistance(last, first, second, -dirZ, dirX, needed);
		ChatReporter.suggestNextThrow(player, Math.min(left, right), left <= right ? "left" : "right");
	}

	private static double separationDistance(EyeThrow last, StrongholdSolver.Candidate first,
			StrongholdSolver.Candidate second, double sideX, double sideZ, double needed) {
		for (double d = 16.0; d <= MAX_SEPARATION_DISTANCE; d += 8.0) {
			double px = last.playerX + sideX * d;
			double pz = last.playerZ + sideZ * d;
			double separation = Angles.difference(
					Angles.bearingOf(first.chunkX * 16.0 - px, first.chunkZ * 16.0 - pz),
					Angles.bearingOf(second.chunkX * 16.0 - px, second.chunkZ * 16.0 - pz));
			if (Math.abs(separation) >= needed) {
				return d;
			}
		}
		// No sidestep splits the top two chunks; the largest one is still the best hint.
		return MAX_SEPARATION_DISTANCE;
	}

	private void checkArrival(LocalPlayer player) {
		// Only a found stronghold ends the search; walking through a low-confidence
		// guess must not throw the measurements away.
		if (best == null || !finalPrinted) {
			return;
		}
		ChunkPos chunk = player.chunkPosition();
		if (chunk.x() == best.chunkX && chunk.z() == best.chunkZ) {
			ChatReporter.arrived(player);
			clearMeasurements();
		}
	}

	private void clearMeasurements() {
		clearThrows();
		tracker.discardMeasurements();
	}

	private void clearThrows() {
		throwsList.clear();
		best = null;
		finalPrinted = false;
	}

	public void reset(LocalPlayer player) {
		int count = throwsList.size();
		clearMeasurements();
		ChatReporter.resetDone(player, count);
	}

	public void undo(LocalPlayer player) {
		if (throwsList.isEmpty()) {
			ChatReporter.nothingToUndo(player);
			return;
		}
		throwsList.remove(throwsList.size() - 1);
		best = null;
		finalPrinted = false;
		ChatReporter.undoDone(player, throwsList.size());
		if (!throwsList.isEmpty()) {
			EyeConfig config = EyeConfig.get();
			StrongholdSolver.Result result = StrongholdSolver.solve(throwsList, config.standardDeviation);
			if (result != null) {
				best = result.best;
				if (best.probability * 100.0 >= config.confidenceThreshold) {
					ChatReporter.finalMessage(player, best);
					finalPrinted = true;
				} else {
					ChatReporter.undoGuess(player, best);
				}
			}
		}
	}
}
