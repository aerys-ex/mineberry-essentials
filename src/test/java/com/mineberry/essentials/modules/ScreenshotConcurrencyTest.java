package com.mineberry.essentials.modules;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenshotConcurrencyTest {
    @TempDir
    Path temp;

    @Test
    void sameTimestampAllocationsAreReservedBeforeAsyncWrites() throws Exception {
        ScreenshotFileAllocator allocator = new ScreenshotFileAllocator();
        int count = 24;
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Path>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < count; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    return allocator.allocate(temp, "2026-12-11_12.00.00");
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            Set<Path> unique = new HashSet<>();
            for (Future<Path> future : futures) unique.add(future.get(5, TimeUnit.SECONDS));
            assertEquals(count, unique.size());
            assertTrue(unique.contains(temp.resolve("2026-12-11_12.00.00.png")));
            assertTrue(unique.contains(temp.resolve("2026-12-11_12.00.00_24.png")));
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void reservationReleaseDoesNotBypassExistingFiles() throws Exception {
        ScreenshotFileAllocator allocator = new ScreenshotFileAllocator();
        Path first = allocator.allocate(temp, "stamp");
        Files.write(first, new byte[]{1});
        allocator.release(first);
        assertEquals(temp.resolve("stamp_2.png"), allocator.allocate(temp, "stamp"));

        ScreenshotFileAllocator abandoned = new ScreenshotFileAllocator();
        Path reusable = abandoned.allocate(temp, "abandoned");
        abandoned.release(reusable);
        assertEquals(reusable, abandoned.allocate(temp, "abandoned"));
    }

    @Test
    void concurrentClipboardCopiesKeepIndependentRetriesAndFailureReasons() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger busyAttempts = new AtomicInteger();
        AtomicInteger busyPauses = new AtomicInteger();
        long[] pauses = {500, 1000, 2000};
        try {
            Future<ClipboardCopyOperation.Result> missing = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return ClipboardCopyOperation.execute(() -> ClipboardCopyOperation.Outcome.TOOL_MISSING,
                        pauses, millis -> { throw new AssertionError("missing tools must not be retried"); });
            });
            Future<ClipboardCopyOperation.Result> busy = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return ClipboardCopyOperation.execute(() -> busyAttempts.incrementAndGet() < 4
                                ? ClipboardCopyOperation.Outcome.RETRYABLE_FAILURE : ClipboardCopyOperation.Outcome.SUCCESS,
                        pauses, millis -> busyPauses.incrementAndGet());
            });
            Future<ClipboardCopyOperation.Result> immediate = pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return ClipboardCopyOperation.execute(() -> ClipboardCopyOperation.Outcome.SUCCESS,
                        pauses, millis -> { throw new AssertionError("successful copy must not sleep"); });
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            ClipboardCopyOperation.Result missingResult = missing.get(5, TimeUnit.SECONDS);
            ClipboardCopyOperation.Result busyResult = busy.get(5, TimeUnit.SECONDS);
            ClipboardCopyOperation.Result immediateResult = immediate.get(5, TimeUnit.SECONDS);
            assertFalse(missingResult.success());
            assertTrue(missingResult.toolMissing());
            assertEquals(1, missingResult.attempts());
            assertTrue(busyResult.success());
            assertFalse(busyResult.toolMissing(), "another operation's missing tool must not leak into this result");
            assertEquals(4, busyResult.attempts());
            assertEquals(3, busyPauses.get());
            assertTrue(immediateResult.success());
            assertEquals(1, immediateResult.attempts());
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }
}
