package com.autoeyes;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SearchQueueTest {
	private final ArrayDeque<Runnable> worker = new ArrayDeque<>();
	private final ArrayDeque<Runnable> client = new ArrayDeque<>();
	private final SearchQueue queue = new SearchQueue(worker::add);
	private final List<Integer> reports = new ArrayList<>();

	@Test
	void undoWaitsForThePreviousReport() {
		queue.submit(client::add, search -> search.add(new EyeThrow(0, 0, 0, 0, 0), 0.01, 1000),
				(search, result) -> reports.add(search.size()), Assertions::fail);
		queue.submit(client::add, search -> {
			search.undo(0.01);
			return search.size();
		}, (search, remaining) -> reports.add(remaining), Assertions::fail);
		worker.remove().run();
		assertTrue(queue.busy());
		assertTrue(worker.isEmpty());
		assertTrue(reports.isEmpty());
		client.remove().run();
		worker.remove().run();
		client.remove().run();
		assertEquals(List.of(1, 0), reports);
		assertFalse(queue.busy());
	}

	@Test
	void resetBetweenSolveAndDeliveryDropsStaleReportsAndQueuedWork() {
		queue.submit(client::add, search -> search.add(new EyeThrow(0, 0, 0, 0, 0), 0.01, 1000),
				(search, result) -> reports.add(search.size()), Assertions::fail);
		queue.submit(client::add, search -> fail("Old queued work ran after reset"),
				(search, result) -> reports.add(-1), Assertions::fail);
		worker.remove().run();
		queue.clear();
		assertFalse(queue.busy());
		queue.submit(client::add, ThrowHistory::size, (search, size) -> reports.add(size), Assertions::fail);
		client.remove().run();
		while (!worker.isEmpty()) {
			worker.remove().run();
			client.remove().run();
		}
		assertEquals(List.of(0), reports);
	}

	@Test
	void failureDoesNotBlockLaterMeasurements() {
		queue.submit(client::add, search -> {
			throw new IllegalStateException();
		}, (search, result) -> fail(), failure -> reports.add(-1));
		queue.submit(client::add, ThrowHistory::size, (search, size) -> reports.add(size), Assertions::fail);
		for (int i = 0; i < 2; i++) {
			worker.remove().run();
			client.remove().run();
		}
		assertEquals(List.of(-1, 0), reports);
	}

	@Test
	void pendingWorkIsBoundedAndRejectsSubmissionsUntilAReportCompletes() {
		for (int i = 0; i < SearchQueue.MAX_PENDING; i++) {
			assertTrue(queue.submit(client::add, ThrowHistory::size,
					(search, size) -> reports.add(size), Assertions::fail));
		}
		assertTrue(queue.full());
		assertTrue(queue.busy());
		assertFalse(queue.submit(client::add, ThrowHistory::size,
				(search, size) -> reports.add(-1), Assertions::fail));

		for (int i = 0; i < SearchQueue.MAX_PENDING; i++) {
			worker.remove().run();
			assertTrue(queue.busy());
			client.remove().run();
		}
		assertEquals(SearchQueue.MAX_PENDING, reports.size());
		assertFalse(queue.full());
		assertFalse(queue.busy());
		assertTrue(queue.submit(client::add, ThrowHistory::size,
				(search, size) -> reports.add(99), Assertions::fail));
		worker.remove().run();
		client.remove().run();
		assertEquals(99, reports.getLast());
	}

	@Test
	void aThrowingReportNotifiesFailureAndReleasesTheQueue() {
		assertTrue(queue.submit(client::add, ThrowHistory::size, (search, size) -> {
			throw new IllegalStateException("chat unavailable");
		}, failure -> reports.add(-1)));
		worker.remove().run();
		client.remove().run();
		assertEquals(List.of(-1), reports);
		assertFalse(queue.busy());
		assertTrue(queue.submit(client::add, ThrowHistory::size,
				(search, size) -> reports.add(size), Assertions::fail));
		worker.remove().run();
		client.remove().run();
		assertEquals(List.of(-1, 0), reports);
	}
}
