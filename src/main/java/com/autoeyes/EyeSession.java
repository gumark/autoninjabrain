package com.autoeyes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.concurrent.ForkJoinPool;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Tracks thrown eyes of ender and turns them into measurements. */
public class EyeSession {
	private final EyeTracker tracker = new EyeTracker();
	private final PlayerPath playerPath = new PlayerPath();
	private final Confirmation confirmation = new Confirmation();
	private final SearchQueue changes = new SearchQueue(ForkJoinPool.commonPool());

	private ClientLevel lastLevel;
	private EyeThrow last;
	private StrongholdSolver.Result prediction;
	private int reportedCount;
	private boolean conflict;
	private double lastSigma;
	private int lastThreshold;
	private int lastResetDistance;

	void usedEye(ClientLevel level, double x, double z) {
		enterLevel(level);
		playerPath.recordUse(x, z);
		tracker.usedEye(x, z);
	}

	private void enterLevel(ClientLevel level) {
		if (level != lastLevel) {
			clearThrows();
			tracker.clear();
			playerPath.clear();
			lastLevel = level;
		}
	}

	public void tick(Minecraft minecraft) {
		ClientLevel level = minecraft.level;
		LocalPlayer player = minecraft.player;
		if (level == null || player == null) {
			enterLevel(null);
			return;
		}

		enterLevel(level);
		if (!level.dimension().equals(Level.OVERWORLD)) {
			return;
		}

		refreshSettings(EyeConfig.get());
		scan(level, player);
		checkArrival(player);
	}

	private void refreshSettings(EyeConfig config) {
		if (changes.full()) {
			return; // Retry on a later tick without marking these settings as applied.
		}
		double sigma = config.standardDeviation;
		boolean rescore = sigma != lastSigma;
		if (!rescore && lastThreshold == config.confidenceThreshold && lastResetDistance == config.resetDistance) {
			return;
		}
		lastSigma = sigma;
		lastThreshold = config.confidenceThreshold;
		lastResetDistance = config.resetDistance;
		if (reportedCount > 0 || changes.busy()) {
			enqueue(search -> {
				if (rescore) {
					search.recompute(sigma);
				}
				return search.result();
			}, (player, result) -> {
				if (!conflict && reportedCount > 0 && sigma == EyeConfig.get().standardDeviation) {
					showPrediction(player, result, true);
				}
			});
		}
	}

	private void scan(ClientLevel level, LocalPlayer player) {
		tracker.beginTick();
		double playerX = player.getX();
		double playerZ = player.getZ();
		playerPath.record(playerX, playerZ);
		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof EyeOfEnder eye)) {
				continue;
			}
			// Between server corrections the entity extrapolates from quantized velocity.
			var position = eye.getPositionCodec().getBase();
			tracker.observe(eye.getUUID(), position.x, position.z);
		}

		for (EyeTracker.Measurement measurement : tracker.endTick()) {
			finish(player, measurement);
		}
	}

	private void finish(LocalPlayer player, EyeTracker.Measurement trackedEye) {
		LineFit fit = LineFit.fit(trackedEye.samples, trackedEye.playerX, trackedEye.playerZ);
		EyeThrow eyeThrow = fit == null ? null : anchoredThrow(fit, trackedEye, playerPath);
		if (eyeThrow == null) {
			ChatReporter.unreliableThrow(player, trackedEye.samples.size());
			return;
		}
		EyeConfig config = EyeConfig.get();
		double sigma = config.standardDeviation;
		int resetDistance = config.resetDistance;
		AutoEyesClient.LOG.debug("Eye fit: x={} z={} bearing={} sigma={} baseline={} rms={} samples={}",
				eyeThrow.x, eyeThrow.z, eyeThrow.angle, eyeThrow.sigma(sigma), fit.baseline, fit.rmsResidual,
				trackedEye.samples.size());
		enqueue(search -> {
			EyeThrow previous = search.last();
			double moved = previous == null ? 0.0 : Math.hypot(eyeThrow.playerX - previous.playerX,
					eyeThrow.playerZ - previous.playerZ);
			return new Addition(search.add(eyeThrow, sigma, resetDistance), moved, sigma);
		}, this::report);
	}

	private record Addition(ThrowHistory.Outcome outcome, double moved, double sigma) {}

	/** Anchors the validated launch candidate on the fitted ray so its origin agrees with the bearing. */
	static EyeThrow anchoredThrow(LineFit fit, EyeTracker.Measurement trackedEye, PlayerPath playerPath) {
		double minimumError = fit.minimumError(trackedEye.samples);
		if (!Double.isFinite(minimumError)) {
			return null;
		}
		double[] start = playerPath.findStart(fit, trackedEye.playerX, trackedEye.playerZ, trackedEye.useTick);
		if (start == null) {
			return null;
		}
		double[] origin = fit.project(start[0], start[1]);
		// A nearby eye approaching from behind also fits the infinite line, but not the launch ray.
		double[] first = trackedEye.samples.getFirst();
		double radians = Math.toRadians(fit.angle);
		double forward = (first[1] - origin[1]) * Math.cos(radians) - (first[0] - origin[0]) * Math.sin(radians);
		if (forward < -PlayerPath.MAX_LAUNCH_DISTANCE) {
			return null;
		}
		return new EyeThrow(origin[0], origin[1], fit.angle, start[0], start[1], minimumError);
	}

	/** Serialize history changes with their client-thread reports. A reset detaches the old history. */
	private <T> void enqueue(Function<ThrowHistory, T> operation, BiConsumer<LocalPlayer, T> completed) {
		Minecraft client = Minecraft.getInstance();
		boolean queued = changes.submit(client, operation, (search, value) -> {
			if (client.level == lastLevel && client.player != null) {
				reportedCount = search.size();
				last = search.last();
				prediction = search.result();
				completed.accept(client.player, value);
			}
		}, failure -> {
			confirmation.clear();
			AutoEyesClient.LOG.error("Could not update the stronghold prediction", failure);
			if (client.level == lastLevel && client.player != null) {
				ChatReporter.searchFailed(client.player);
			}
		});
		if (!queued && client.player != null) {
			ChatReporter.queueFull(client.player);
		}
	}

	private void report(LocalPlayer player, Addition change) {
		switch (change.outcome()) {
			case FULL -> {
				ChatReporter.historyFull(player);
				return;
			}
			case INVALID -> {
				if (reportedCount == 0) {
					confirmation.clear();
					conflict = false;
					if (change.moved() > 0.0) {
						tracker.discardMeasurements();
						ChatReporter.newSearch(player, change.moved());
					}
				}
				ChatReporter.noCandidates(player);
				return;
			}
			case CONFLICT -> {
				conflict = true;
				confirmation.clear();
				ChatReporter.conflictingThrow(player);
				return;
			}
			case RESET -> {
				tracker.discardMeasurements();
				confirmation.clear();
				ChatReporter.newSearch(player, change.moved());
			}
			case SWITCHED -> {
				confirmation.clear();
				ChatReporter.switchedTarget(player);
			}
			case ACCEPTED -> {}
		}
		conflict = false;
		if (change.sigma() != EyeConfig.get().standardDeviation) {
			confirmation.clear();
			return; // The settings refresh will report the rescored history.
		}
		if (reportedCount == 1) {
			ChatReporter.firstThrow(player, last, prediction);
		} else {
			ChatReporter.laterThrow(player, reportedCount, last, prediction);
		}
		showPrediction(player, prediction, false);
	}

	private void showPrediction(LocalPlayer player, StrongholdSolver.Result result, boolean restored) {
		EyeConfig config = EyeConfig.get();
		boolean announce = confirmation.update(result, config.confidenceThreshold);
		if (result == null) {
			ChatReporter.noCandidates(player);
		} else if (announce) {
			ChatReporter.finalMessage(player, result.best);
		} else if (result.best.probability * 100.0 < config.confidenceThreshold) {
			if (restored) {
				ChatReporter.undoGuess(player, result.best);
			}
			ThrowGuidance destination = ThrowGuidance.suggest(last, result.guidance,
					config.standardDeviation, config.resetDistance);
			if (destination != null) {
				ChatReporter.suggestNextThrow(player, destination);
			}
		}
	}

	private void checkArrival(LocalPlayer player) {
		if (reportedCount == 0 || changes.busy()) {
			return;
		}
		ChunkPos chunk = player.chunkPosition();
		if (confirmation.arrived(chunk.x(), chunk.z())) {
			ChatReporter.arrived(player);
			clearMeasurements();
		}
	}

	private void clearMeasurements() {
		clearThrows();
		tracker.discardMeasurements();
	}

	private void clearThrows() {
		changes.clear();
		last = null;
		prediction = null;
		reportedCount = 0;
		conflict = false;
		confirmation.clear();
	}

	public void reset(LocalPlayer player) {
		int count = reportedCount;
		clearMeasurements();
		ChatReporter.resetDone(player, count);
	}

	public void undo(LocalPlayer player) {
		if (reportedCount == 0 && !changes.busy()) {
			ChatReporter.nothingToUndo(player);
			return;
		}
		double sigma = EyeConfig.get().standardDeviation;
		enqueue(search -> {
			if (search.size() == 0) {
				return false;
			}
			search.undo(sigma);
			return true;
		}, (current, removed) -> {
			if (!removed) {
				ChatReporter.nothingToUndo(current);
				return;
			}
			confirmation.clear();
			conflict = false;
			ChatReporter.undoDone(current, reportedCount);
			if (reportedCount > 0 && sigma == EyeConfig.get().standardDeviation) {
				showPrediction(current, prediction, true);
			}
		});
	}
}
