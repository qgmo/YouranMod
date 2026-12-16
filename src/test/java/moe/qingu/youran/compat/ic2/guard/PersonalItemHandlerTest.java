package moe.qingu.youran.compat.ic2.guard;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 有主人的 IC2 方块实体对外的物品栏接口：格数照旧，不开放的格子什么都做不了，开放的格子交给 IC2 带面的接口（这里用 Forge 的
 * {@link ItemStackHandler} 代替）；开放的格子真变了才通知。
 */
class PersonalItemHandlerTest {
    final List<PersonalItemHandler> changes = new ArrayList<>();

    @BeforeAll
    static void boot() {
        Bootstrap.register();
    }

    private static boolean[] allClosed(int n) {
        return new boolean[n];
    }

    /** 个人保险箱：54 格，一格都不开放；里面明明有东西，接口里也看不到、拿不走、改不了 */
    @Test
    void personalChestKeeps54SlotsButShowsAndTakesNothing() {
        ItemStackHandler inside = new ItemStackHandler(54);
        inside.setStackInSlot(0, new ItemStack(Items.DIAMOND, 32));
        inside.setStackInSlot(5, new ItemStack(Items.GOLD_INGOT, 16));
        PersonalItemHandler handler = new PersonalItemHandler(allClosed(54), inside, changes::add);

        assertEquals(54, handler.getSlots());
        for (int i = 0; i < 54; i++) {
            assertTrue(handler.getStackInSlot(i).isEmpty());
            assertTrue(handler.extractItem(i, 64, false).isEmpty());
            assertFalse(handler.isItemValid(i, new ItemStack(Items.DIAMOND)));
            assertEquals(64, handler.getSlotLimit(i));
        }
        ItemStack dirt = new ItemStack(Items.APPLE, 3);
        assertSame(dirt, handler.insertItem(1, dirt, false));
        handler.setStackInSlot(0, ItemStack.EMPTY);
        handler.setStackInSlot(2, new ItemStack(Items.DIAMOND, 64));

        assertEquals(32, inside.getStackInSlot(0).getCount());
        assertEquals(16, inside.getStackInSlot(5).getCount());
        assertTrue(inside.getStackInSlot(1).isEmpty());
        assertTrue(inside.getStackInSlot(2).isEmpty());
        assertTrue(changes.isEmpty());
    }

    /** 交易机：要价、出价不开放；付款格、出货格开放 */
    @Test
    void tradeOMatOwnerSlotsAreBlankCustomerSlotsWork() {
        ItemStackHandler inside = new ItemStackHandler(4);
        inside.setStackInSlot(0, new ItemStack(Items.APPLE, 3));
        inside.setStackInSlot(1, new ItemStack(Items.DIAMOND, 1));
        inside.setStackInSlot(3, new ItemStack(Items.DIAMOND, 2));
        PersonalItemHandler handler = new PersonalItemHandler(new boolean[]{false, false, true, true}, inside, changes::add);

        assertEquals(4, handler.getSlots());
        assertTrue(handler.getStackInSlot(0).isEmpty());
        assertTrue(handler.getStackInSlot(1).isEmpty());
        assertEquals(2, handler.getStackInSlot(3).getCount());
        // 要价、出价：改不了、拿不走
        handler.setStackInSlot(1, new ItemStack(Items.DIAMOND, 64));
        assertTrue(handler.extractItem(1, 1, false).isEmpty());
        assertEquals(1, inside.getStackInSlot(1).getCount());
        assertEquals(3, inside.getStackInSlot(0).getCount());
        assertTrue(changes.isEmpty());

        // 付款：放进去
        ItemStack rest = handler.insertItem(2, new ItemStack(Items.APPLE, 1), false);
        assertTrue(rest.isEmpty());
        assertEquals(1, inside.getStackInSlot(2).getCount());
        assertEquals(1, changes.size());
        // 取货
        assertEquals(2, handler.extractItem(3, 64, false).getCount());
        assertEquals(2, changes.size());
        assertSame(handler, changes.get(1));
    }

    @Test
    void simulatingOrFailingDoesNotCountAsAChange() {
        ItemStackHandler inside = new ItemStackHandler(2);
        inside.setStackInSlot(1, new ItemStack(Items.DIAMOND, 2));
        PersonalItemHandler handler = new PersonalItemHandler(new boolean[]{true, true}, inside, changes::add);

        handler.insertItem(0, new ItemStack(Items.APPLE, 1), true);
        handler.extractItem(1, 1, true);
        // 已经满了的放不进（剩下的和放的一样多）、空格子取不出
        inside.setStackInSlot(0, new ItemStack(Items.APPLE, 64));
        ItemStack apple = new ItemStack(Items.APPLE, 1);
        assertEquals(1, handler.insertItem(0, apple, false).getCount());
        assertTrue(handler.extractItem(0, 0, false).isEmpty());
        assertTrue(handler.insertItem(0, ItemStack.EMPTY, false).isEmpty());
        assertTrue(changes.isEmpty());

        handler.setStackInSlot(1, ItemStack.EMPTY);
        assertEquals(1, changes.size());
    }

    @Test
    void slotsOutsideTheInventoryAreClosed() {
        PersonalItemHandler handler = new PersonalItemHandler(new boolean[]{true}, new ItemStackHandler(1), null);
        assertTrue(handler.getStackInSlot(-1).isEmpty());
        assertTrue(handler.getStackInSlot(1).isEmpty());
        assertEquals(0, handler.getSlotLimit(1));
        ItemStack apple = new ItemStack(Items.APPLE);
        assertSame(apple, handler.insertItem(1, apple, false));
        // 没有监听也不出错
        handler.setStackInSlot(0, new ItemStack(Items.APPLE));
        assertEquals(1, handler.getStackInSlot(0).getCount());
    }

    @Test
    void openSlotsFollowGroupsAndTheFaceMapping() {
        // 交易机的建法：要价 1、出价 1、付款 1、出货 1
        int[] sizes = {1, 1, 1, 1};
        boolean[] groupOpen = {false, false, true, true};
        assertArrayEquals(new boolean[]{false, false, true, true}, PersonalItemHandler.openSlots(sizes, groupOpen, new int[]{0, 1, 2, 3}));
        // 面给的顺序换了、对应不上的格子当不开放
        assertArrayEquals(new boolean[]{true, false, false, false}, PersonalItemHandler.openSlots(sizes, groupOpen, new int[]{3, 0, 7, -1}));
        // 一组多格
        assertArrayEquals(new boolean[]{false, false, true, true, true},
                PersonalItemHandler.openSlots(new int[]{2, 3}, new boolean[]{false, true}, new int[]{0, 1, 2, 3, 4}));
    }

    @Test
    void theHandlerKeepsItsOwnCopyOfTheLayout() {
        boolean[] open = {true};
        PersonalItemHandler handler = new PersonalItemHandler(open, new ItemStackHandler(1), null);
        open[0] = false;
        assertTrue(handler.isItemValid(0, new ItemStack(Items.APPLE)));
    }
}
