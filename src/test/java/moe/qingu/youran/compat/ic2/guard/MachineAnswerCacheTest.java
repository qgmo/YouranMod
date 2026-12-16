package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 机器问保护插件的答案缓存：用假时钟，不看真实时间 */
class MachineAnswerCacheTest {
    static final UUID ALICE = new UUID(1, 1);
    static final UUID BOB = new UUID(2, 2);
    long now = 5_000_000L;
    final MachineAnswerCache cache = new MachineAnswerCache(10_000L, 60_000L, 3, () -> now);

    @Test
    void unknownUntilAsked() {
        assertNull(cache.get(0, 1, 2, 3, null));
        cache.put(0, 1, 2, 3, null, false);
        assertEquals(Boolean.FALSE, cache.get(0, 1, 2, 3, null));
    }

    @Test
    void deniedRemembersLongerThanAllowed() {
        cache.put(0, 1, 64, 1, null, true);
        cache.put(0, 2, 64, 2, null, false);
        now += 9_999;
        assertEquals(Boolean.TRUE, cache.get(0, 1, 64, 1, null));
        now += 1;
        // 许的过了 10 秒要重新问；不许的还记着
        assertNull(cache.get(0, 1, 64, 1, null));
        assertEquals(Boolean.FALSE, cache.get(0, 2, 64, 2, null));
        now += 49_999;
        assertEquals(Boolean.FALSE, cache.get(0, 2, 64, 2, null));
        now += 1;
        assertNull(cache.get(0, 2, 64, 2, null));
    }

    @Test
    void sameCellAskedAsDifferentPeopleIsSeparate() {
        cache.put(0, 7, 70, 7, ALICE, true);
        cache.put(0, 7, 70, 7, null, false);
        assertEquals(Boolean.TRUE, cache.get(0, 7, 70, 7, ALICE));
        assertEquals(Boolean.FALSE, cache.get(0, 7, 70, 7, null));
        assertNull(cache.get(0, 7, 70, 7, BOB));
    }

    @Test
    void dimensionsAndCoordinatesAreSeparate() {
        cache.put(0, 1, 1, 1, null, false);
        assertNull(cache.get(-1, 1, 1, 1, null));
        assertNull(cache.get(0, 1, 2, 1, null));
        assertNull(cache.get(0, 1, 1, 2, null));
        assertNull(cache.get(0, 2, 1, 1, null));
    }

    @Test
    void newerAnswerReplacesOlder() {
        cache.put(0, 1, 1, 1, null, false);
        cache.put(0, 1, 1, 1, null, true);
        assertEquals(Boolean.TRUE, cache.get(0, 1, 1, 1, null));
        assertEquals(1, cache.size());
    }

    @Test
    void boundedAndDropsTheOldest() {
        cache.put(0, 1, 0, 0, null, false);
        cache.put(0, 2, 0, 0, null, false);
        cache.put(0, 3, 0, 0, null, false);
        cache.put(0, 4, 0, 0, null, false);
        assertEquals(3, cache.size());
        assertNull(cache.get(0, 1, 0, 0, null));
        assertEquals(Boolean.FALSE, cache.get(0, 4, 0, 0, null));
    }

    @Test
    void clockGoingBackwardsForgets() {
        cache.put(0, 1, 1, 1, null, false);
        now -= 1;
        assertNull(cache.get(0, 1, 1, 1, null));
    }

    /** 泵每 tick 问同一格：一分钟里只有第一次真的去问保护插件 */
    @Test
    void pumpAskingEveryTickHitsThePluginOncePerMinute() {
        int asked = 0;
        for (int tick = 0; tick < 1200; tick++) {
            Boolean known = cache.get(0, 9, 60, 9, null);
            if (known == null) {
                asked++;
                cache.put(0, 9, 60, 9, null, false);
            } else {
                assertFalse(known);
            }
            now += 50;
        }
        assertEquals(1, asked);
        // 一分钟一到再问一次
        assertNull(cache.get(0, 9, 60, 9, null));
        assertTrue(cache.size() <= 3);
    }
}
