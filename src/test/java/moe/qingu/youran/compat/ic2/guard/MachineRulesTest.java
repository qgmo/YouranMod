package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** IC2 机器改方块前哪些要问保护插件 */
class MachineRulesTest {
    @Test
    void unchangedBlocksAreNotAsked() {
        // 同一个状态
        assertFalse(MachineRules.changes(true, false, false));
        assertFalse(MachineRules.changes(true, true, true));
        // 空气换空气
        assertFalse(MachineRules.changes(false, true, true));
    }

    @Test
    void breakingPlacingAndReplacingAreAsked() {
        // 拆：方块换成空气
        assertTrue(MachineRules.changes(false, false, true));
        // 放：往空气里放
        assertTrue(MachineRules.changes(false, true, false));
        // 换：泥土换成沙子
        assertTrue(MachineRules.changes(false, false, false));
    }

    @Test
    void minerAsksOnlyForSolidBlocksIc2WouldMine() {
        assertTrue(MachineRules.minerAsks(true, false, false));
        // IC2 自己说不能挖的（基岩、箱子、过滤掉的）照原样跳过，不问
        assertFalse(MachineRules.minerAsks(false, false, false));
        // 空气挖了不改世界
        assertFalse(MachineRules.minerAsks(true, true, false));
        // 流体交给泵
        assertFalse(MachineRules.minerAsks(true, false, true));
    }

    @Test
    void terraformFailsWhenAnythingWasDenied() {
        assertTrue(MachineRules.terraformSucceeded(true, false));
        assertFalse(MachineRules.terraformSucceeded(true, true));
        assertFalse(MachineRules.terraformSucceeded(false, false));
        assertFalse(MachineRules.terraformSucceeded(false, true));
    }

    @Test
    void cacheSettingsAreSane() {
        assertTrue(MachineRules.DENY_TTL >= MachineRules.ALLOW_TTL);
        assertTrue(MachineRules.CACHE_CAPACITY > 0);
    }
}
