package moe.qingu.youran.logic.handheld;

import moe.qingu.youran.logic.handheld.VanishedContainer.Action;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanishedContainerTest {
    /** 客户端那边一律不管（IC2 自己就不保存） */
    @Test
    void clientSideNeverHandled() {
        for (int bits = 0; bits < 8; bits++) {
            assertEquals(Action.PASS, VanishedContainer.decide(false, (bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0));
        }
    }

    /** 容器物品还在：照 IC2 原来的走 */
    @Test
    void containerPresentPasses() {
        assertEquals(Action.PASS, VanishedContainer.decide(true, false, false, false));
        assertEquals(Action.PASS, VanishedContainer.decide(true, false, true, false));
    }

    /** IC2 自己已经清空的（丢出去、点击移走）：不管，哪怕容器物品是空的 */
    @Test
    void clearedByIc2Passes() {
        assertEquals(Action.PASS, VanishedContainer.decide(true, false, true, true));
    }

    /** 容器物品没了、IC2 还没清空：头一次收尾 */
    @Test
    void vanishedIsHandledOnce() {
        assertEquals(Action.FIRST, VanishedContainer.decide(true, false, false, true));
    }

    /** 收过尾之后（那时已经置了 cleared）每次保存都只是把又放进来的东西掉出去 */
    @Test
    void afterHandledAlwaysFlush() {
        for (int bits = 0; bits < 4; bits++) {
            assertEquals(Action.FLUSH, VanishedContainer.decide(true, true, (bits & 1) != 0, (bits & 2) != 0));
        }
    }

    /** 封住界面：只在服务端、容器物品不在玩家身上时 */
    @Test
    void sealedOnlyOnServerWhenContainerLeftThePlayer() {
        assertTrue(VanishedContainer.sealed(true, false));
        assertFalse(VanishedContainer.sealed(true, true));
        assertFalse(VanishedContainer.sealed(false, false));
        assertFalse(VanishedContainer.sealed(false, true));
    }

    @Test
    void unsavedWholeSlotWhenNothingSaved() {
        assertEquals(5, VanishedContainer.unsaved("iron", 5, null, 0));
        assertEquals(5, VanishedContainer.unsaved("iron", 5, "iron", 0));
    }

    @Test
    void unsavedOnlyTheExtraOfSameKind() {
        assertEquals(3, VanishedContainer.unsaved("iron", 5, "iron", 2));
        assertEquals(0, VanishedContainer.unsaved("iron", 2, "iron", 2));
        assertEquals(0, VanishedContainer.unsaved("iron", 1, "iron", 2));
    }

    @Test
    void unsavedWholeSlotWhenDifferentKind() {
        assertEquals(4, VanishedContainer.unsaved("gold", 4, "iron", 64));
    }

    @Test
    void unsavedNothingInEmptySlot() {
        assertEquals(0, VanishedContainer.unsaved(null, 0, "iron", 2));
        assertEquals(0, VanishedContainer.unsaved("iron", 0, null, 0));
        assertEquals(0, VanishedContainer.unsaved("iron", -1, null, 0));
    }

    /** 日志里要有玩家名、界面类型、还剩几格、掉了什么 */
    @Test
    void describeFirst() {
        String s = VanishedContainer.describe(true, "Alice", "ic2.core.item.tool.HandHeldToolbox", 2, 0, 0, true);
        assertTrue(s.contains("玩家 Alice"), s);
        assertTrue(s.contains("界面 ic2.core.item.tool.HandHeldToolbox"), s);
        assertTrue(s.contains("里面还有 2 格东西"), s);
        assertTrue(s.contains("不另外掉出"), s);
        assertTrue(s.contains("什么都没掉"), s);
        assertTrue(s.contains("不抛 IC2 原来的崩溃报告"), s);

        // 日志里不带 IC2 崩溃报告的标题：服主拿那个标题搜日志时，搜到的只该是真的崩溃
        assertFalse(s.contains("vanished"), s);

        String d = VanishedContainer.describe(true, "Alice", "X", 3, 1, 5, true);
        assertTrue(d.contains("里面还有 3 格东西"), d);
        assertTrue(d.contains("还没存进去的 1 组共 5 件掉在玩家脚下"), d);
        assertFalse(d.contains("什么都没掉"), d);

        String empty = VanishedContainer.describe(true, "Alice", "X", 0, 0, 0, true);
        assertTrue(empty.contains("里面还有 0 格东西"), empty);
        assertFalse(empty.contains("不另外掉出"), empty);
    }

    /** 分不清存了什么时：说明什么都不掉，不说“随它走” */
    @Test
    void describeUnknownSaved() {
        String s = VanishedContainer.describe(true, "Alice", "X", 2, 0, 0, false);
        assertTrue(s.contains("玩家 Alice"), s);
        assertTrue(s.contains("里面还有 2 格东西"), s);
        assertTrue(s.contains("分不清哪些已经存进去，什么都不掉"), s);
        assertFalse(s.contains("随它走"), s);
        assertTrue(s.contains("不抛 IC2 原来的崩溃报告"), s);
    }

    @Test
    void describeFlush() {
        String s = VanishedContainer.describe(false, "Alice", "X", 1, 1, 3, true);
        assertTrue(s.contains("之后又有东西放进界面"), s);
        assertTrue(s.contains("玩家 Alice"), s);
        assertTrue(s.contains("界面 X"), s);
        assertTrue(s.contains("还没存进去的 1 组共 3 件掉在玩家脚下"), s);
        assertFalse(s.contains("不抛"), s);
    }
}
