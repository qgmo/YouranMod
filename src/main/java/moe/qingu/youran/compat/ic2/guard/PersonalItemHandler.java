package moe.qingu.youran.compat.ic2.guard;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * IC2 有主人的方块实体（个人保险箱、交易机、能量交易机）对外给的物品栏 capability（无侧与带面的都是它）。
 *
 * <p>格数与 IC2 原来给的一样（保险箱 54、交易机 4、能量交易机 4），这样不管客户端是旧版（拿到 IC2 原来的接口）还是新版，
 * 别的模组（如匠魂合成站）在两端按 capability 搭出来的界面格子数都一样、编号对得上。每一格：
 * <ul>
 *     <li>不对外开放的格子（{@link PersonalInventoryRules#open}：保险箱的内容、交易机的要价与出价、能量交易机的要价与升级）
 *     读出来是空的、放不进、取不出、写不进；</li>
 *     <li>对外开放的格子（付款格、出货格、充电格）交给 IC2 自己带面的接口（{@code SidedInvWrapper}），照 IC2 原来的检查。</li>
 * </ul>
 * 开放的格子真的被放进、取出、改写时告诉 {@link Listener}（服务端据此把旁边玩家开着的界面整个重发一次，见 {@link PersonalResync}）。
 */
public final class PersonalItemHandler implements IItemHandlerModifiable {
    /** 开放的格子真的变了 */
    public interface Listener {
        void changed(PersonalItemHandler handler);
    }

    private final boolean[] open;
    private final IItemHandlerModifiable sided;
    @Nullable
    private final Listener listener;

    /**
     * @param open     每一格是否对外开放（下标与 {@code sided} 的格子一一对应，长度就是格数）
     * @param sided    IC2 自己给的带面的接口，开放的格子交给它
     * @param listener 开放的格子变了时告诉谁；可为 null
     */
    public PersonalItemHandler(boolean[] open, IItemHandlerModifiable sided, @Nullable Listener listener) {
        this.open = open.clone();
        this.sided = sided;
        this.listener = listener;
    }

    /**
     * 这个接口每一格开不开放。{@code groupSizes[k]} 是方块实体第 k 组格子（IC2 的一个 {@code InvSlot}）的格数，{@code groupOpen[k]} 是这组开不开放
     * （{@link PersonalInventoryRules#open}）；方块实体的格子下标按组依次排下去。{@code face} 是这个面的接口第 i 格对应方块实体的哪一格
     * （{@code getSlotsForFace}）。对应不上的格子当不开放。
     */
    public static boolean[] openSlots(int[] groupSizes, boolean[] groupOpen, int[] face) {
        int size = 0;
        for (int groupSize : groupSizes) {
            size += groupSize;
        }
        boolean[] byIndex = new boolean[size];
        int index = 0;
        for (int k = 0; k < groupSizes.length; k++) {
            for (int i = 0; i < groupSizes[k]; i++) {
                byIndex[index++] = groupOpen[k];
            }
        }
        boolean[] open = new boolean[face.length];
        for (int i = 0; i < face.length; i++) {
            open[i] = face[i] >= 0 && face[i] < byIndex.length && byIndex[face[i]];
        }
        return open;
    }

    private boolean open(int slot) {
        return slot >= 0 && slot < open.length && open[slot];
    }

    private void changed() {
        if (listener != null) {
            listener.changed(this);
        }
    }

    @Override
    public int getSlots() {
        return open.length;
    }

    @Nonnull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return open(slot) ? sided.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    @Nonnull
    @Override
    public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
        if (!open(slot) || stack.isEmpty()) {
            return stack;
        }
        ItemStack rest = sided.insertItem(slot, stack, simulate);
        if (!simulate && rest.getCount() != stack.getCount()) {
            changed();
        }
        return rest;
    }

    @Nonnull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (!open(slot)) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = sided.extractItem(slot, amount, simulate);
        if (!simulate && !taken.isEmpty()) {
            changed();
        }
        return taken;
    }

    @Override
    public void setStackInSlot(int slot, @Nonnull ItemStack stack) {
        if (!open(slot)) {
            return;
        }
        sided.setStackInSlot(slot, stack);
        changed();
    }

    @Override
    public int getSlotLimit(int slot) {
        // 不开放的格子也照原来的上限答（有的模组拿上限算“装了几成”），反正放不进
        return slot >= 0 && slot < open.length ? sided.getSlotLimit(slot) : 0;
    }

    @Override
    public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
        return open(slot) && sided.isItemValid(slot, stack);
    }
}
