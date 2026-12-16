package moe.qingu.youran.compat.ic2;

import moe.qingu.youran.YouranMod;
import moe.qingu.youran.logic.handheld.VanishedContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;

/**
 * IC2 手持物品界面的容器被点击之前的检查（{@code mixin.ic2} 里两个手持容器的 {@code slotClick} 开头调用）：
 * 容器物品已经不在这个玩家身上时，这次点击不执行，界面关掉。
 *
 * <p>“不在身上”用 IC2 自己的判据 {@code isUsableByPlayer}（鼠标和物品栏里按物品 + uid 找那件，找不到为假；
 * 容器物品成了 0 个时必然找不到）。玩家把容器物品拿在鼠标上仍算在身上，IC2 自己处理的那些点击（拿起、按 Q 丢）在点之前都还在身上，照常通过。
 * 为什么要拦见 {@link VanishedContainer#sealed}。
 */
public final class HandHeldClickGuard {
    private HandHeldClickGuard() {
    }

    /**
     * @param base 容器对应的手持物品界面（{@code ContainerBase.base}）
     * @return 这次点击不执行（调用方返回空物品）
     */
    public static boolean reject(Container container, IInventory base, int slot, int button, ClickType type, EntityPlayer player) {
        if (!VanishedContainer.sealed(!player.getEntityWorld().isRemote, base.isUsableByPlayer(player))) {
            return false;
        }
        YouranMod.LOG.warn("IC2 手持物品界面的容器物品已经不在玩家身上，这次点击不执行、界面关掉：玩家 {}，界面 {}，点击 {}（格 {}，键 {}）",
                player.getName(), base.getClass().getName(), type, slot, button);
        // 同原版发现界面不能用了时的关法；关的时候 IC2 照常保存（物品成了 0 个时由 HandHeldRescue 收尾）
        if (player.openContainer == container) {
            player.closeScreen();
        }
        return true;
    }
}
