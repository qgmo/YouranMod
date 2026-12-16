package moe.qingu.youran.compat.ic2.guard;

/**
 * IC2 “有主人”的方块实体（个人保险箱、交易机、能量交易机，即实现了 {@code IPersonalBlock} 的）对外的物品栏接口怎么收。
 *
 * <p>IC2 自己给每一格定了对外开放的方式（{@code InvSlot} 的进 / 出）：保险箱的 54 格、交易机的“要价”“出价”两格、能量交易机的
 * “要价”与升级格都是不进不出的——这些东西属于主人，只有主人在界面里能动，IC2 自己的取料按 {@code getPrivilegedInventory(主人)} 走。
 * 带面的接口（{@code SidedInvWrapper}、原版漏斗）照这个开放方式检查，挡得住；但无侧的物品栏 capability（{@code InvWrapper}）
 * 和直接调方块实体的原版物品栏方法（{@code getStackInSlot}、{@code decrStackSize}、{@code setInventorySlotContents}……）
 * 不查，任何模组都能越过主人读、取、改。这里定规矩：
 * <ul>
 *     <li>无侧的物品栏 capability 不给；带面的照 IC2 原样，只有整个方块实体没有一格对外开放时（个人保险箱）也不给——
 *     那时带面的接口本来就什么都放不进、取不出，给出去只会让别的模组读到里面有什么、或者不经检查改写；</li>
 *     <li>直接调原版物品栏方法时，不对外开放的格子读出来是空的、取不出、写不进；对外开放的格子照原样（能出的才能取）。</li>
 * </ul>
 * 只是规矩，不碰游戏对象，单元测试直接测。
 */
public final class PersonalInventoryRules {
    private PersonalInventoryRules() {
    }

    /** 物品栏 capability 给不给 */
    public static boolean exposeItemHandler(boolean nullSide, boolean anyOpenSlot) {
        return !nullSide && anyOpenSlot;
    }

    /** 这一格对外开放没有（IC2 定的能进或能出） */
    public static boolean open(boolean canInput, boolean canOutput) {
        return canInput || canOutput;
    }

    /** 读这一格（{@code getStackInSlot}） */
    public static boolean canRead(boolean canInput, boolean canOutput) {
        return open(canInput, canOutput);
    }

    /** 从这一格取走（{@code decrStackSize}、{@code removeStackFromSlot}）：只有能出的格子 */
    public static boolean canTake(boolean canInput, boolean canOutput) {
        return canOutput;
    }

    /**
     * 整格改写（{@code setInventorySlotContents}）：对外开放的格子照原样。带面的接口和 IC2 自己的自动化（推入能进的格子、从能出的格子
     * 取走后写回剩下的）都用它，所以能进或能出的都放行；不进不出的不许。
     */
    public static boolean canWrite(boolean canInput, boolean canOutput) {
        return open(canInput, canOutput);
    }
}
