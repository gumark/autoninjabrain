package com.autoeyes;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** Each history belongs to a single ordered sequence of solves and client-thread reports. */
final class SearchQueue {
	static final int MAX_PENDING = 64;
	private final Executor worker;
	private CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);
	private volatile ThrowHistory active = new ThrowHistory();
	private int pending;

	SearchQueue(Executor worker) {
		this.worker = worker;
	}

	boolean busy() {
		return pending != 0;
	}

	boolean full() {
		return pending >= MAX_PENDING;
	}

	void clear() {
		active = new ThrowHistory();
		tail = CompletableFuture.completedFuture(null);
		pending = 0;
	}

	<T> boolean submit(Executor client, Function<ThrowHistory, T> change, BiConsumer<ThrowHistory, T> report,
			Consumer<Throwable> failed) {
		if (full()) {
			return false;
		}
		pending++;
		ThrowHistory search = active;
		tail = tail.thenApplyAsync(ignored -> search == active ? change.apply(search) : null, worker)
				.handleAsync((value, failure) -> {
					if (search == active) {
						pending--;
						if (failure != null) {
							failed.accept(failure);
						} else {
							try {
								report.accept(search, value);
							} catch (RuntimeException e) {
								failed.accept(e);
							}
						}
					}
					return null;
				}, client);
		return true;
	}
}
