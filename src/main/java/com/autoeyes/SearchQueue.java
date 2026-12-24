package com.autoeyes;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** Each history belongs to a single ordered sequence of solves and client-thread reports. */
final class SearchQueue {
	private final Executor worker;
	private CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);
	private volatile ThrowHistory active = new ThrowHistory();

	SearchQueue(Executor worker) {
		this.worker = worker;
	}

	boolean busy() {
		return !tail.isDone();
	}

	void clear() {
		active = new ThrowHistory();
		tail = CompletableFuture.completedFuture(null);
	}

	<T> void submit(Executor client, Function<ThrowHistory, T> change, BiConsumer<ThrowHistory, T> report,
			Consumer<Throwable> failed) {
		ThrowHistory search = active;
		tail = tail.thenApplyAsync(ignored -> search == active ? change.apply(search) : null, worker)
				.handleAsync((value, failure) -> {
					if (search == active) {
						if (failure != null) {
							failed.accept(failure);
						} else {
							report.accept(search, value);
						}
					}
					return null;
				}, client);
	}
}
