package com.autoeyes;

/**
 * Tracks the candidate currently confirmed by the confidence threshold, if any.
 * A confirmation only needs a fresh announcement when a different chunk becomes
 * confirmed or when no chunk was confirmed before.
 */
final class Confirmation {
	private StrongholdSolver.Candidate confirmed;

	/**
	 * Recomputes the confirmed candidate from the latest result and threshold.
	 * Returns true when a fresh final announcement is needed.
	 */
	boolean update(StrongholdSolver.Result result, int threshold) {
		StrongholdSolver.Candidate next = null;
		if (result != null && result.best != null && result.best.probability * 100.0 >= threshold) {
			next = result.best;
		}
		if (next == null) {
			confirmed = null;
			return false;
		}
		boolean changed = confirmed == null
				|| confirmed.chunkX != next.chunkX
				|| confirmed.chunkZ != next.chunkZ;
		confirmed = next;
		return changed;
	}

	boolean arrived(int chunkX, int chunkZ) {
		return confirmed != null && confirmed.chunkX == chunkX && confirmed.chunkZ == chunkZ;
	}

	void clear() {
		confirmed = null;
	}
}
