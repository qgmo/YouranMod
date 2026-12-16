package moe.qingu.youran.compat.ic2;

import moe.qingu.youran.logic.handheld.VanishedContainer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import javax.annotation.Nullable;
import java.util.function.Consumer;

/**
 * IC2 手持物品界面（{@code ic2.core.item.tool.HandHeldInventory}：工具箱、收容箱、作物分析仪、扫描仪、EU 表、升级配置）保存时，
 * 容器物品已经被别处减成 0 个的收尾（{@code mixin.ic2.HandHeldInventoryMixin} 在 {@code save()} 开头调用）。
 *
 * <p>IC2 原来的做法是抛崩溃报告“Hand held container stack vanished”：玩家每 tick 的检查里关界面时抛一次（Sponge 接住），
 * 网络 tick 里再抛一次（玩家被踢），断线清理里第三次没人接，整个服务器崩掉。能把那件物品减成 0 的路径不少
 * （/clear；SpongeForge 下丢出主手物品不经过 IC2 的 {@code onDroppedByPlayer}；放进物品展示框；被别的模组整理挪位），
 * 所以这里不管是谁减的，只管收尾：不抛，记一条警告，界面清空。
 *
 * <p>里面的东西掉不掉、为什么，见 {@link VanishedContainer}。这个类不引用 IC2 的类（没装 IC2 时也能测）。
 */
public final class HandHeldRescue {
    /** 这次保存的处理结果 */
    public static final class Outcome {
        public final VanishedContainer.Action action;
        /** 界面里还有东西的格数（收尾之前） */
        public final int slotsLeft;
        public final int droppedStacks;
        public final int droppedItems;
        /** 知不知道容器物品的数据里存了什么（不知道时分不清哪些没存进去，什么都不掉） */
        public final boolean savedKnown;

        Outcome(VanishedContainer.Action action, int slotsLeft, int droppedStacks, int droppedItems, boolean savedKnown) {
            this.action = action;
            this.slotsLeft = slotsLeft;
            this.droppedStacks = droppedStacks;
            this.droppedItems = droppedItems;
            this.savedKnown = savedKnown;
        }

        /** 这次保存由这里收尾了，IC2 原来的 {@code save()} 不用再走 */
        public boolean handled() {
            return action != VanishedContainer.Action.PASS;
        }

        /** 要不要记日志：头一次发现总记；之后只在又掉了东西时记 */
        public boolean worthLogging() {
            return action == VanishedContainer.Action.FIRST || droppedStacks > 0;
        }
    }

    private static final Outcome PASS = new Outcome(VanishedContainer.Action.PASS, 0, 0, 0, true);

    private HandHeldRescue() {
    }

    /**
     * @param simulating     IC2 的 {@code isSimulating()}
     * @param handledBefore  这个界面之前已经在这里收过尾
     * @param cleared        IC2 的 {@code cleared}
     * @param containerEmpty 容器物品是不是空的（IC2 的 {@code StackUtil.isEmpty}，和它抛异常的条件一致）
     * @param containerStack 容器物品（数量 0 的那个对象，数据还在上面：最后一次存进去的内容）
     * @param inventory      界面里的东西；收尾时全部清成 null（同 IC2 的 {@code clear()}）
     * @param drop           把一组东西掉在玩家脚下（给的是新复制出来的，不是界面里的那个对象）
     */
    public static Outcome onSave(boolean simulating, boolean handledBefore, boolean cleared, boolean containerEmpty,
                                 @Nullable ItemStack containerStack, ItemStack[] inventory, Consumer<ItemStack> drop) {
        VanishedContainer.Action action = VanishedContainer.decide(simulating, handledBefore, cleared, containerEmpty);
        if (action == VanishedContainer.Action.PASS) {
            return PASS;
        }
        // 头一次：和容器物品数据里最后存的内容比；之后再放进来的：那件物品早没了，什么都没存过
        boolean first = action == VanishedContainer.Action.FIRST;
        // IC2 开界面时就给容器物品建了数据，正常不会没有；真没有（或者连物品对象都没有）就是分不清存了什么，宁可不掉
        boolean savedKnown = !first || (containerStack != null && containerStack.getTagCompound() != null);
        NBTTagCompound[] saved = first ? savedSlots(containerStack, inventory.length) : new NBTTagCompound[inventory.length];
        int slotsLeft = 0;
        int droppedStacks = 0;
        int droppedItems = 0;
        for (int i = 0; i < inventory.length; i++) {
            ItemStack stack = inventory[i];
            inventory[i] = null;
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            slotsLeft++;
            if (!savedKnown) {
                continue;
            }
            NBTTagCompound s = saved[i];
            int n = VanishedContainer.unsaved(key(stack.writeToNBT(new NBTTagCompound())), stack.getCount(),
                    s == null ? null : key(s), s == null ? 0 : s.getByte("Count"));
            if (n > 0) {
                ItemStack out = stack.copy();
                out.setCount(n);
                drop.accept(out);
                droppedStacks++;
                droppedItems += n;
            }
        }
        return new Outcome(action, slotsLeft, droppedStacks, droppedItems, savedKnown);
    }

    /**
     * 关界面时调 IC2 手持物品界面的 {@code onGuiClosed}，抛了运行时异常就交给 {@code onError}、不再往外抛
     * （{@code mixin.ic2} 里两个手持容器的 {@code onContainerClosed} 用）。
     *
     * <p>兜底用：关界面这一步在玩家断线清理里没有任何人接异常，抛出来就是崩服；在玩家自己的 tick 里抛出来，
     * 界面关不掉，下一处检查再抛一次。接住以后容器照常往下关（鼠标上的东西照常掉出来），界面内容以物品数据里最后存的为准。
     * 只接运行时异常，{@code Error}（内存不够之类）照旧往外抛。
     *
     * @return 有没有正常走完
     */
    public static boolean guardedClose(Runnable close, Consumer<RuntimeException> onError) {
        try {
            close.run();
            return true;
        } catch (RuntimeException e) {
            onError.accept(e);
            return false;
        }
    }

    /** 容器物品数据里各格存的东西（IC2 的格式：{@code Items} 列表，每项带 {@code Slot}）；没存的格为 null */
    private static NBTTagCompound[] savedSlots(@Nullable ItemStack containerStack, int size) {
        NBTTagCompound[] saved = new NBTTagCompound[size];
        NBTTagCompound nbt = containerStack == null ? null : containerStack.getTagCompound();
        if (nbt == null) {
            return saved;
        }
        NBTTagList items = nbt.getTagList("Items", 10);
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound item = items.getCompoundTagAt(i);
            int slot = item.getByte("Slot");
            if (slot >= 0 && slot < size) {
                saved[slot] = item;
            }
        }
        return saved;
    }

    /** “同一种东西”的判据：物品存档数据去掉格号与数量（剩下物品、损伤值、数据、能力数据） */
    private static NBTTagCompound key(NBTTagCompound item) {
        NBTTagCompound key = item.copy();
        key.removeTag("Slot");
        key.removeTag("Count");
        return key;
    }
}
