package com.moulberry.flashback.exporting;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class PerfectFramesSyncTest {

    @Test
    void flushLoopSettlesImmediatelyWhenQueuesAreEmpty() {
        AtomicInteger packetDrains = new AtomicInteger();
        boolean settled = PerfectFrames.flushLoop(
            packetDrains::incrementAndGet,
            () -> 0,
            () -> false,
            16,
            System.nanoTime() + 1_000_000_000L
        );

        assertTrue(settled);
        assertEquals(2, packetDrains.get());
    }

    @Test
    void flushLoopDrainsMultiPassChainedLightWorkCompletely() {
        AtomicInteger remainingWaves = new AtomicInteger(4);
        AtomicInteger drainedItems = new AtomicInteger();

        boolean settled = PerfectFrames.flushLoop(
            () -> {},
            () -> {
                int w = remainingWaves.getAndDecrement();
                if (w > 0) {
                    drainedItems.addAndGet(25);
                    return 25;
                }
                return 0;
            },
            () -> remainingWaves.get() > 0,
            16,
            System.nanoTime() + 1_000_000_000L
        );

        assertTrue(settled);
        assertEquals(100, drainedItems.get());
    }

    @Test
    void flushLoopStopsSafelyAtPassLimit() {
        AtomicInteger passes = new AtomicInteger();
        boolean settled = PerfectFrames.flushLoop(
            () -> {},
            () -> {
                passes.incrementAndGet();
                return 1;
            },
            () -> true,
            5,
            System.nanoTime() + 1_000_000_000L
        );

        assertFalse(settled);
        assertEquals(5, passes.get());
    }

    @Test
    void flushLoopStopsSafelyAtDeadline() {
        AtomicInteger passes = new AtomicInteger();
        boolean settled = PerfectFrames.flushLoop(
            () -> {},
            () -> {
                passes.incrementAndGet();
                return 1;
            },
            () -> true,
            1000,
            System.nanoTime() - 1L
        );

        assertFalse(settled);
        assertEquals(1, passes.get());
    }

}
