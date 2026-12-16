package moe.qingu.youran.compat.ic2.guard;

import ic2.core.block.IInventorySlotHolder;
import ic2.core.block.invslot.InvSlot;
import ic2.core.block.invslot.InvSlotOutput;
import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 有主人的 IC2 方块实体对外的物品栏接口：规矩本身，再拿 IC2 自己的格子类型（按保险箱、交易机的建法）对一遍 */
class PersonalInventoryRulesTest {
    @BeforeAll
    static void boot() {
        Bootstrap.register();
    }

    @Test
    void nullSideItemHandlerIsNeverExposed() {
        assertFalse(PersonalInventoryRules.exposeItemHandler(true, true));
        assertFalse(PersonalInventoryRules.exposeItemHandler(true, false));
    }

    @Test
    void sidedItemHandlerOnlyWhenSomethingIsOpen() {
        // 交易机、能量交易机：有对外开放的格子，带面的照 IC2 原样给
        assertTrue(PersonalInventoryRules.exposeItemHandler(false, true));
        // 个人保险箱：一格都不开放，带面的也不给
        assertFalse(PersonalInventoryRules.exposeItemHandler(false, false));
    }

    @Test
    void closedSlotCannotBeReadTakenOrWritten() {
        assertFalse(PersonalInventoryRules.open(false, false));
        assertFalse(PersonalInventoryRules.canRead(false, false));
        assertFalse(PersonalInventoryRules.canTake(false, false));
        assertFalse(PersonalInventoryRules.canWrite(false, false));
    }

    @Test
    void inputOnlySlotCanBeReadAndWrittenButNotTaken() {
        assertTrue(PersonalInventoryRules.canRead(true, false));
        assertTrue(PersonalInventoryRules.canWrite(true, false));
        assertFalse(PersonalInventoryRules.canTake(true, false));
    }

    @Test
    void outputSlotsCanBeTaken() {
        assertTrue(PersonalInventoryRules.canRead(false, true));
        assertTrue(PersonalInventoryRules.canTake(false, true));
        assertTrue(PersonalInventoryRules.canWrite(false, true));
        assertTrue(PersonalInventoryRules.canTake(true, true));
    }

    /** 个人保险箱的 54 格内容：IC2 建成不进不出，全都关着；整台没有一格开放，带面的接口也不给 */
    @Test
    void personalChestContentIsClosed() {
        Holder chest = new Holder();
        InvSlot content = new InvSlot(chest, "content", InvSlot.Access.NONE, 54);
        assertFalse(PersonalInventoryRules.canRead(content.canInput(), content.canOutput()));
        assertFalse(PersonalInventoryRules.canTake(content.canInput(), content.canOutput()));
        assertFalse(PersonalInventoryRules.canWrite(content.canInput(), content.canOutput()));
        assertFalse(PersonalInventoryRules.exposeItemHandler(false, chest.anyOpen()));
    }

    /** 交易机：要价、出价两格属于主人，关着；付款格能进、出货格能出，照原样 */
    @Test
    void tradeOMatKeepsOwnerSlotsClosedAndCustomerSlotsOpen() {
        Holder tradeOMat = new Holder();
        InvSlot demand = new InvSlot(tradeOMat, "demand", InvSlot.Access.NONE, 1);
        InvSlot offer = new InvSlot(tradeOMat, "offer", InvSlot.Access.NONE, 1);
        InvSlot input = new InvSlot(tradeOMat, "input", InvSlot.Access.I, 1, InvSlot.InvSide.TOP);
        InvSlotOutput output = new InvSlotOutput(tradeOMat, "output", 1);
        for (InvSlot owners : new InvSlot[]{demand, offer}) {
            assertFalse(PersonalInventoryRules.canRead(owners.canInput(), owners.canOutput()));
            assertFalse(PersonalInventoryRules.canTake(owners.canInput(), owners.canOutput()));
            assertFalse(PersonalInventoryRules.canWrite(owners.canInput(), owners.canOutput()));
        }
        assertTrue(PersonalInventoryRules.canWrite(input.canInput(), input.canOutput()));
        assertFalse(PersonalInventoryRules.canTake(input.canInput(), input.canOutput()));
        assertTrue(PersonalInventoryRules.canTake(output.canInput(), output.canOutput()));
        assertTrue(PersonalInventoryRules.exposeItemHandler(false, tradeOMat.anyOpen()));
        assertFalse(PersonalInventoryRules.exposeItemHandler(true, tradeOMat.anyOpen()));
    }

    /** 只用来建格子的方块实体替身：IC2 的格子建的时候把自己登记到这里 */
    @SuppressWarnings("rawtypes")
    private static final class Holder implements IInventorySlotHolder {
        final List<InvSlot> slots = new ArrayList<>();

        boolean anyOpen() {
            for (InvSlot slot : slots) {
                if (PersonalInventoryRules.open(slot.canInput(), slot.canOutput())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public ic2.core.block.TileEntityBlock getParent() {
            return null;
        }

        @Override
        public InvSlot getInventorySlot(String name) {
            for (InvSlot slot : slots) {
                if (slot.name.equals(name)) {
                    return slot;
                }
            }
            return null;
        }

        @Override
        public void addInventorySlot(InvSlot slot) {
            slots.add(slot);
        }

        @Override
        public int getBaseIndex(InvSlot slot) {
            int index = 0;
            for (InvSlot s : slots) {
                if (s == slot) {
                    return index;
                }
                index += s.size();
            }
            return -1;
        }
    }
}
