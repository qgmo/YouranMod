package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 日志限频：用假时钟，不看真实时间 */
class WarnLimiterTest {
    long now = 1_000_000L;
    final WarnLimiter limiter = new WarnLimiter(10_000L, 3, () -> now);

    @Test
    void onePerPlayerAndReasonPerInterval() {
        assertTrue(limiter.tryAcquire("Alice", "远"));
        assertFalse(limiter.tryAcquire("Alice", "远"));
        now += 9_999;
        assertFalse(limiter.tryAcquire("Alice", "远"));
        now += 1;
        assertTrue(limiter.tryAcquire("Alice", "远"));
        assertFalse(limiter.tryAcquire("Alice", "远"));
    }

    @Test
    void playersAndReasonsAreSeparate() {
        assertTrue(limiter.tryAcquire("Alice", "远"));
        assertTrue(limiter.tryAcquire("Bob", "远"));
        assertTrue(limiter.tryAcquire("Alice", "没开界面"));
        assertFalse(limiter.tryAcquire("Bob", "远"));
        assertFalse(limiter.tryAcquire("Alice", "没开界面"));
    }

    @Test
    void boundedAndDropsTheOldest() {
        assertTrue(limiter.tryAcquire("A", "x"));
        assertTrue(limiter.tryAcquire("B", "x"));
        assertTrue(limiter.tryAcquire("C", "x"));
        assertTrue(limiter.tryAcquire("D", "x"));
        assertEquals(3, limiter.size());
        // 最早的那项被丢了，所以又能记；别的还在限着
        assertFalse(limiter.tryAcquire("C", "x"));
        assertFalse(limiter.tryAcquire("D", "x"));
        assertTrue(limiter.tryAcquire("A", "x"));
        assertEquals(3, limiter.size());
    }

    @Test
    void clockGoingBackwardsDoesNotSilenceForever() {
        assertTrue(limiter.tryAcquire("Alice", "远"));
        now -= 500_000;
        assertTrue(limiter.tryAcquire("Alice", "远"));
        assertFalse(limiter.tryAcquire("Alice", "远"));
    }
}
