package moe.qingu.youran.compat.ic2;

import moe.qingu.youran.logic.handheld.VanishedContainer.Action;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用原版物品照 IC2 手持物品界面的存法摆一遍（容器物品的数据里 {@code Items} 列表、每项带 {@code Slot}），
 * 再把容器物品减成 0 个，看 {@link HandHeldRescue} 怎么收尾。拿箱子当“容器物品”，不用 IC2 的类。
 */
class HandHeldRescueTest {
    @BeforeAll
    static void boot() {
        Bootstrap.register();
    }

    /** 照 IC2 的 {@code HandHeldInventory.save()} 把界面内容写进容器物品的数据 */
    static void save(ItemStack container, ItemStack[] inventory) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < inventory.length; i++) {
            if (inventory[i] != null && !inventory[i].isEmpty()) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setByte("Slot", (byte) i);
                inventory[i].writeToNBT(tag);
                list.appendTag(tag);
            }
        }
        if (container.getTagCompound() == null) {
            container.setTagCompound(new NBTTagCompound());
        }
        container.getTagCompound().setTag("Items", list);
    }

    /** 9 格的界面：第 0 格 2 个铁锭、第 3 格 1 个金锭，都存进了容器物品 */
    static ItemStack[] savedInventory(ItemStack container) {
        ItemStack[] inv = new ItemStack[9];
        inv[0] = new ItemStack(Items.IRON_INGOT, 2);
        inv[3] = new ItemStack(Items.GOLD_INGOT, 1);
        save(container, inv);
        return inv;
    }

    static ItemStack container() {
        ItemStack c = new ItemStack(Items.CHEST_MINECART);
        c.setTagCompound(new NBTTagCompound());
        c.getTagCompound().setInteger("uid", 42);
        return c;
    }

    static void assertAllNull(ItemStack[] inv) {
        for (ItemStack s : inv) {
            assertNull(s);
        }
    }

    /** 数量减成 0 以后，原来那个对象上的数据还在：比“存进去了什么”靠它 */
    @Test
    void dataStaysOnEmptiedStack() {
        ItemStack c = container();
        savedInventory(c);
        c.shrink(1);
        assertTrue(c.isEmpty());
        assertEquals(2, c.getTagCompound().getTagList("Items", 10).tagCount());
    }

    /** 容器物品还在：不管，界面里的东西原样 */
    @Test
    void containerPresentIsLeftAlone() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        ItemStack iron = inv[0];
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, c.isEmpty(), c, inv, drops::add);
        assertEquals(Action.PASS, o.action);
        assertFalse(o.handled());
        assertFalse(o.worthLogging());
        assertSame(iron, inv[0]);
        assertTrue(drops.isEmpty());
    }

    /** 客户端那边、IC2 已经清空的：不管 */
    @Test
    void clientSideAndClearedAreLeftAlone() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        c.setCount(0);
        List<ItemStack> drops = new ArrayList<>();
        assertFalse(HandHeldRescue.onSave(false, false, false, true, c, inv, drops::add).handled());
        assertFalse(HandHeldRescue.onSave(true, false, true, true, c, inv, drops::add).handled());
        assertEquals(2, inv[0].getCount());
        assertTrue(drops.isEmpty());
    }

    /** 关界面时发现容器物品没了（生产上的情形）：界面内容和存进去的一样，什么都不掉，界面清空 */
    @Test
    void vanishedAtCloseDropsNothing() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        c.setCount(0);
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, c.isEmpty(), c, inv, drops::add);
        assertEquals(Action.FIRST, o.action);
        assertTrue(o.handled());
        assertTrue(o.worthLogging());
        assertTrue(o.savedKnown);
        assertEquals(2, o.slotsLeft);
        assertEquals(0, o.droppedStacks);
        assertEquals(0, o.droppedItems);
        assertTrue(drops.isEmpty());
        assertAllNull(inv);
    }

    /** 刚放进空格、还没存进去的一组：整组掉出来（掉的是复制品），存过的不掉 */
    @Test
    void newlyPlacedStackIsDropped() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        c.setCount(0);
        ItemStack diamonds = new ItemStack(Items.DIAMOND, 3);
        inv[5] = diamonds;
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertEquals(3, o.slotsLeft);
        assertEquals(1, o.droppedStacks);
        assertEquals(3, o.droppedItems);
        assertEquals(1, drops.size());
        assertSame(Items.DIAMOND, drops.get(0).getItem());
        assertEquals(3, drops.get(0).getCount());
        assertNotSame(diamonds, drops.get(0));
        assertAllNull(inv);
    }

    /** 原地叠多了（存的是 2 个、现在 5 个）：只掉多出来的 3 个 */
    @Test
    void onlyTheExtraOfAGrownStackIsDropped() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        c.setCount(0);
        inv[0].grow(3);
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertEquals(1, o.droppedStacks);
        assertEquals(3, o.droppedItems);
        assertSame(Items.IRON_INGOT, drops.get(0).getItem());
        assertEquals(3, drops.get(0).getCount());
        assertAllNull(inv);
    }

    /** 这一格换成了别的东西（存的是铁锭，现在是钻石）：钻石整组掉 */
    @Test
    void replacedSlotDropsTheNewStack() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        c.setCount(0);
        inv[0] = new ItemStack(Items.DIAMOND, 1);
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertEquals(1, o.droppedStacks);
        assertSame(Items.DIAMOND, drops.get(0).getItem());
    }

    /** 同一种物品但数据或损伤值不同，算别的东西 */
    @Test
    void differentDataOrDamageCountsAsDifferent() {
        ItemStack c = container();
        ItemStack[] inv = new ItemStack[9];
        inv[0] = new ItemStack(Items.IRON_PICKAXE, 1, 10);
        inv[1] = new ItemStack(Items.IRON_INGOT, 2);
        save(c, inv);
        c.setCount(0);
        inv[0] = new ItemStack(Items.IRON_PICKAXE, 1, 11);
        inv[1] = new ItemStack(Items.IRON_INGOT, 2);
        inv[1].setTagCompound(new NBTTagCompound());
        inv[1].getTagCompound().setString("mark", "x");
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertEquals(2, o.droppedStacks);
        assertEquals(3, o.droppedItems);
        assertEquals(11, drops.get(0).getItemDamage());
        assertEquals("x", drops.get(1).getTagCompound().getString("mark"));
    }

    /** 带数据的东西没动过：和存进去的一样，不掉 */
    @Test
    void unchangedStackWithDataIsNotDropped() {
        ItemStack c = container();
        ItemStack[] inv = new ItemStack[9];
        inv[2] = new ItemStack(Items.IRON_PICKAXE, 1, 10);
        inv[2].setTagCompound(new NBTTagCompound());
        inv[2].getTagCompound().setInteger("charge", 300);
        save(c, inv);
        c.setCount(0);
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertEquals(1, o.slotsLeft);
        assertEquals(0, o.droppedStacks);
        assertTrue(drops.isEmpty());
    }

    /** 从界面里拿走了一些（比存的少）：不掉 */
    @Test
    void takenOutDropsNothing() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        c.setCount(0);
        inv[0].shrink(1);
        inv[3] = null;
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertEquals(1, o.slotsLeft);
        assertEquals(0, o.droppedStacks);
        assertTrue(drops.isEmpty());
        assertAllNull(inv);
    }

    /** 收过尾之后又放进来的：不和容器物品的数据比（那件物品早没了），全掉出来；没有东西时不用记日志 */
    @Test
    void afterHandledEverythingPutInIsDropped() {
        ItemStack c = container();
        ItemStack[] inv = savedInventory(c);
        c.setCount(0);
        List<ItemStack> drops = new ArrayList<>();
        assertEquals(Action.FIRST, HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add).action);
        // 第 0 格又放进和存档里一模一样的 2 个铁锭
        inv[0] = new ItemStack(Items.IRON_INGOT, 2);
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, true, true, true, c, inv, drops::add);
        assertEquals(Action.FLUSH, o.action);
        assertTrue(o.handled());
        assertTrue(o.worthLogging());
        assertEquals(1, o.droppedStacks);
        assertEquals(2, o.droppedItems);
        assertEquals(1, drops.size());
        assertAllNull(inv);
        // 再保存一次（关界面）：没东西，不掉、不用记
        HandHeldRescue.Outcome again = HandHeldRescue.onSave(true, true, true, true, c, inv, drops::add);
        assertEquals(Action.FLUSH, again.action);
        assertFalse(again.worthLogging());
        assertEquals(1, drops.size());
    }

    /** 容器物品上没有数据、或者干脆是 null（IC2 开界面时就建了数据，正常不会这样）：分不清存了什么，什么都不掉，界面照样清空 */
    @Test
    void unknownSavedDataDropsNothing() {
        ItemStack bare = new ItemStack(Items.CHEST_MINECART);
        bare.setCount(0);
        ItemStack[] inv = new ItemStack[9];
        inv[1] = new ItemStack(Items.IRON_INGOT, 4);
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, bare, inv, drops::add);
        assertEquals(Action.FIRST, o.action);
        assertFalse(o.savedKnown);
        assertEquals(1, o.slotsLeft);
        assertEquals(0, o.droppedItems);
        assertAllNull(inv);

        inv[1] = new ItemStack(Items.IRON_INGOT, 4);
        HandHeldRescue.Outcome n = HandHeldRescue.onSave(true, false, false, true, null, inv, drops::add);
        assertFalse(n.savedKnown);
        assertEquals(0, n.droppedItems);
        assertAllNull(inv);
        assertTrue(drops.isEmpty());
    }

    /** 容器物品有数据、只是没有 Items（界面本来是空的，还没存过）：放进去的都算没存进去 */
    @Test
    void dataWithoutItemsMeansNothingSaved() {
        ItemStack c = container();
        c.setCount(0);
        ItemStack[] inv = new ItemStack[9];
        inv[1] = new ItemStack(Items.IRON_INGOT, 4);
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertTrue(o.savedKnown);
        assertEquals(1, o.droppedStacks);
        assertEquals(4, o.droppedItems);
        assertEquals(1, drops.size());
    }

    /** 关界面的兜底：正常走完不报；抛运行时异常就交给 onError、不往外抛 */
    @Test
    void guardedCloseSwallowsRuntimeExceptions() {
        List<RuntimeException> errors = new ArrayList<>();
        int[] ran = {0};
        assertTrue(HandHeldRescue.guardedClose(() -> ran[0]++, errors::add));
        assertEquals(1, ran[0]);
        assertTrue(errors.isEmpty());

        NullPointerException npe = new NullPointerException("nbt");
        assertFalse(HandHeldRescue.guardedClose(() -> {
            throw npe;
        }, errors::add));
        assertEquals(1, errors.size());
        assertSame(npe, errors.get(0));
    }

    /** 兜底只接运行时异常，Error 照旧往外抛 */
    @Test
    void guardedCloseLetsErrorsThrough() {
        List<RuntimeException> errors = new ArrayList<>();
        OutOfMemoryError oom = new OutOfMemoryError("test");
        try {
            HandHeldRescue.guardedClose(() -> {
                throw oom;
            }, errors::add);
            throw new AssertionError("应该抛出来");
        } catch (OutOfMemoryError e) {
            assertSame(oom, e);
        }
        assertTrue(errors.isEmpty());
    }

    /** 存档里格号超出界面大小的项不理会 */
    @Test
    void outOfRangeSavedSlotsAreIgnored() {
        ItemStack c = container();
        ItemStack[] big = new ItemStack[12];
        big[11] = new ItemStack(Items.IRON_INGOT, 2);
        save(c, big);
        c.setCount(0);
        ItemStack[] inv = new ItemStack[9];
        List<ItemStack> drops = new ArrayList<>();
        HandHeldRescue.Outcome o = HandHeldRescue.onSave(true, false, false, true, c, inv, drops::add);
        assertEquals(Action.FIRST, o.action);
        assertEquals(0, o.slotsLeft);
        assertTrue(drops.isEmpty());
    }
}
