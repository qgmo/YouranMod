package moe.qingu.youran.mixin.ic2;

import ic2.core.item.ContainerHandHeldInventory;
import ic2.core.item.tool.HandHeldInventory;
import ic2.core.ContainerBase;
import moe.qingu.youran.YouranMod;
import moe.qingu.youran.compat.ic2.HandHeldClickGuard;
import moe.qingu.youran.compat.ic2.HandHeldRescue;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * IC2 手持物品界面的容器（工具箱、收容箱、作物分析仪、扫描仪，以及升级配置的子界面）：{@code onContainerClosed} 里调
 * {@code HandHeldInventory.onGuiClosed} 的那一步包一层兜底（{@link HandHeldRescue#guardedClose}），抛了运行时异常只记日志，
 * 容器照常往下关。已知会抛的两处各有专门的修补（{@code HandHeldInventoryMixin}、{@code HandHeldAdvancedUpgradeMixin}），
 * 这里防的是还不知道的。
 */
@Mixin(value = ContainerHandHeldInventory.class, remap = false)
public abstract class ContainerHandHeldInventoryMixin {
    /** 点击之前：容器物品已经不在玩家身上时不执行这次点击、关界面（{@link HandHeldClickGuard}） */
    @Inject(method = "slotClick", remap = true, at = @At("HEAD"), cancellable = true)
    private void youran$noClickWithoutContainerItem(int slot, int button, ClickType type, EntityPlayer player, CallbackInfoReturnable<ItemStack> cir) {
        if (HandHeldClickGuard.reject((Container) (Object) this, ((ContainerBase<?>) (Object) this).base, slot, button, type, player)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Redirect(method = "onContainerClosed", remap = true, at = @At(value = "INVOKE", remap = false,
            target = "Lic2/core/item/tool/HandHeldInventory;onGuiClosed(Lnet/minecraft/entity/player/EntityPlayer;)V"))
    private void youran$guardedClose(HandHeldInventory base, EntityPlayer player) {
        HandHeldRescue.guardedClose(() -> base.onGuiClosed(player), e -> YouranMod.LOG.error(
                "IC2 手持物品界面关闭时出错，已接住、容器照常关闭（玩家 {}，界面 {}，容器 {}）",
                player.getName(), base.getClass().getName(), getClass().getName(), e));
    }
}
