package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuardRulesTest {
    @Test
    void reachIsEightBlocksFromFeetToBlockCorner() {
        assertTrue(GuardRules.withinReach(0.5, 64.0, 0.5, 0, 64, 0));
        assertTrue(GuardRules.withinReach(8.0, 64.0, 0.0, 0, 64, 0));
        assertFalse(GuardRules.withinReach(8.01, 64.0, 0.0, 0, 64, 0));
        assertFalse(GuardRules.withinReach(0.0, 72.5, 0.0, 0, 64, 0));
        assertTrue(GuardRules.withinReach(-4.0, 60.0, -4.0, 0, 64, 0));
        assertFalse(GuardRules.withinReach(100000.5, 64.0, 100000.5, 0, 64, 0));
    }
}
