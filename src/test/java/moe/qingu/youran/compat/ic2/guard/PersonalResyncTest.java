package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 交易机之类开放的格子变了以后，哪些玩家的界面要整个重发 */
class PersonalResyncTest {
    @Test
    void playerNextToItWithAnotherScreenOpenIsResent() {
        // 站在合成站前、离交易机两三格
        assertTrue(PersonalResync.resends(false, 2.5 * 2.5));
        // 界面允许的最远处（8 格）再隔一格
        assertTrue(PersonalResync.resends(false, 9.0 * 9.0));
        assertTrue(PersonalResync.resends(false, 16.0 * 16.0));
    }

    @Test
    void playerOnlyLookingAtOwnInventoryIsLeftAlone() {
        assertFalse(PersonalResync.resends(true, 1.0));
    }

    @Test
    void farAwayPlayersAreLeftAlone() {
        assertFalse(PersonalResync.resends(false, 16.01 * 16.01));
        assertFalse(PersonalResync.resends(false, 1000.0 * 1000.0));
    }
}
