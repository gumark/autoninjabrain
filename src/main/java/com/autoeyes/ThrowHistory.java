package com.autoeyes;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the accepted measurements for the current search and quarantines the
 * latest throw that contradicts them. A contradictory throw is kept as pending
 * until the next throw either fits the accepted history (the pending throw was
 * an anomaly) or forms a solvable new pair with it after the player moved
 * between the two throws (the target changed).
 */
public final class ThrowHistory {
	/** Keep undo and every accepted constraint intact instead of silently evicting older rays. */
	static final int MAX_ACCEPTED = 64;
	/** Minimum movement between the pending and corroborating throws, in blocks. */
	private static final double MIN_SWITCH_MOVEMENT = 1.0;

	public enum Outcome {
		ACCEPTED, CONFLICT, SWITCHED, RESET, INVALID, FULL
	}

	private final List<EyeThrow> accepted = new ArrayList<>();
	private StrongholdSolver.Result result;
	private EyeThrow pending;

	/**
	 * Adds a throw to the history. Returns INVALID without accepting the throw
	 * when the throw or configuration is unusable or no solution exists, RESET
	 * when the player moved more than resetDistance from the last accepted throw,
	 * CONFLICT when the throw cannot solve with the accepted history, SWITCHED
	 * when it confirms the pending throw as a new target after movement, and
	 * FULL when another consistent throw would exceed the history limit, and ACCEPTED otherwise.
	 */
	public Outcome add(EyeThrow t, double configuredSigma, int resetDistance) {
		if (!validThrow(t) || !validSigma(configuredSigma) || resetDistance < 0) {
			return Outcome.INVALID;
		}
		boolean reset = !accepted.isEmpty() && distance(t, last()) > resetDistance;
		if (reset) {
			clear();
		}
		List<EyeThrow> trial = new ArrayList<>(accepted.size() + 1);
		trial.addAll(accepted);
		trial.add(t);
		StrongholdSolver.Result solved = StrongholdSolver.solve(trial, configuredSigma);
		if (solved != null) {
			if (accepted.size() >= MAX_ACCEPTED) {
				pending = null; // This throw still resolves any earlier pending anomaly.
				return Outcome.FULL;
			}
			accepted.add(t);
			result = solved;
			pending = null;
			return reset ? Outcome.RESET : Outcome.ACCEPTED;
		}
		if (accepted.isEmpty() || StrongholdSolver.solve(List.of(t), configuredSigma) == null) {
			return Outcome.INVALID;
		}
		if (pending != null) {
			double moved = distance(pending, t);
			if (moved > MIN_SWITCH_MOVEMENT && moved <= resetDistance) {
				StrongholdSolver.Result switched = StrongholdSolver.solve(List.of(pending, t), configuredSigma);
				if (switched != null) {
					accepted.clear();
					accepted.add(pending);
					accepted.add(t);
					result = switched;
					pending = null;
					return Outcome.SWITCHED;
				}
			}
		}
		pending = t;
		return Outcome.CONFLICT;
	}

	public StrongholdSolver.Result result() {
		return result;
	}

	/** Number of accepted throws; the pending throw is not counted. */
	public int size() {
		return accepted.size();
	}

	/** Last accepted throw, or null when no throw is accepted. */
	public EyeThrow last() {
		return accepted.isEmpty() ? null : accepted.get(accepted.size() - 1);
	}

	public void clear() {
		accepted.clear();
		pending = null;
		result = null;
	}

	/** Removes the last accepted throw, drops any pending throw, and re-solves. */
	public void undo(double sigma) {
		if (!validSigma(sigma)) {
			throw new IllegalArgumentException("Bearing error must be finite and positive");
		}
		pending = null;
		if (!accepted.isEmpty()) {
			accepted.remove(accepted.size() - 1);
		}
		result = StrongholdSolver.solve(accepted, sigma);
	}

	/** Re-solves the accepted history after a bearing-error setting change. */
	public void recompute(double sigma) {
		if (!validSigma(sigma)) {
			throw new IllegalArgumentException("Bearing error must be finite and positive");
		}
		result = StrongholdSolver.solve(accepted, sigma);
	}

	private static boolean validThrow(EyeThrow t) {
		return t != null && Double.isFinite(t.x) && Double.isFinite(t.z) && Double.isFinite(t.angle)
				&& Double.isFinite(t.playerX) && Double.isFinite(t.playerZ);
	}

	private static boolean validSigma(double sigma) {
		return Double.isFinite(sigma) && sigma > 0;
	}

	private static double distance(EyeThrow a, EyeThrow b) {
		return Math.hypot(a.playerX - b.playerX, a.playerZ - b.playerZ);
	}
}
