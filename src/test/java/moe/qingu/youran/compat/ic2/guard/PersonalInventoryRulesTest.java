package moe.qingu.youran.compat.ic2.guard;

import ic2.core.block.IInventorySlotHolder;
import ic2.core.block.invslot.InvSlot;
import ic2.core.block.invslot.InvSlotOutput;
import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 有主人的 IC2 方块实体对外的物品栏接口：规矩本身，再拿 IC2 自己的格子类型（按保险箱、交易机的建法）对一遍 */
class PersonalInventoryRulesTest {
    @BeforeAll
    static void boot() {
        Bootstrap.register();
    }

    @Test
    void slotIsOpenWhenItCanGoInOrOut() {
        assertTrue(PersonalInventoryRules.open(true, false));
        assertTrue(PersonalInventoryRules.open(false, true));
        assertTrue(PersonalInventoryRules.open(true, true));
        assertFalse(PersonalInventoryRules.open(false, false));
    }

    /** 物品栏接口的格数和 IC2 原来给的一样（每个面都是全部格子），只是哪些格开放按规矩来 */
    @Test
    void itemHandlerHasTheSameSlotCountAsIc2Gave() {
        Holder tradeOMat = new Holder();
        new InvSlot(tradeOMat, "demand", InvSlot.Access.NONE, 1);
        new InvSlot(tradeOMat, "offer", InvSlot.Access.NONE, 1);
        new InvSlot(tradeOMat, "input", InvSlot.Access.I, 1, InvSlot.InvSide.TOP);
        new InvSlotOutput(tradeOMat, "output", 1);
        assertEquals(4, tradeOMat.handlerOpen().length);
        Holder chest = new Holder();
        new InvSlot(chest, "content", InvSlot.Access.NONE, 54);
        assertEquals(54, chest.handlerOpen().length);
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

    /** 个人保险箱的 54 格内容：IC2 建成不进不出，全都关着；物品栏接口里 54 格全是空壳 */
    @Test
    void personalChestContentIsClosed() {
        Holder chest = new Holder();
        InvSlot content = new InvSlot(chest, "content", InvSlot.Access.NONE, 54);
        assertFalse(PersonalInventoryRules.canRead(content.canInput(), content.canOutput()));
        assertFalse(PersonalInventoryRules.canTake(content.canInput(), content.canOutput()));
        assertFalse(PersonalInventoryRules.canWrite(content.canInput(), content.canOutput()));
        assertArrayEquals(new boolean[54], chest.handlerOpen());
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
        assertArrayEquals(new boolean[]{false, false, true, true}, tradeOMat.handlerOpen());
    }

    /** 只用来建格子的方块实体替身：IC2 的格子建的时候把自己登记到这里 */
    @SuppressWarnings("rawtypes")
    private static final class Holder implements IInventorySlotHolder {
        final List<InvSlot> slots = new ArrayList<>();

        /** 照 Mixin 的做法算物品栏接口每格开不开放（IC2 每个面都给全部格子、顺序不变） */
        boolean[] handlerOpen() {
            int[] sizes = new int[slots.size()];
            boolean[] groupOpen = new boolean[slots.size()];
            int total = 0;
            for (int k = 0; k < sizes.length; k++) {
                sizes[k] = slots.get(k).size();
                groupOpen[k] = PersonalInventoryRules.open(slots.get(k).canInput(), slots.get(k).canOutput());
                total += sizes[k];
            }
            int[] face = new int[total];
            for (int i = 0; i < total; i++) {
                face[i] = i;
            }
            return PersonalItemHandler.openSlots(sizes, groupOpen, face);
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
