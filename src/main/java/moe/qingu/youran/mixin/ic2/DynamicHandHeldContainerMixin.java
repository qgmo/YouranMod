package moe.qingu.youran.mixin.ic2;

import ic2.core.gui.dynamic.DynamicHandHeldContainer;
import ic2.core.item.tool.HandHeldInventory;
import moe.qingu.youran.YouranMod;
import moe.qingu.youran.compat.ic2.HandHeldRescue;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * IC2 按界面定义文件生成的手持物品界面容器（高级弹出 / 高级抽入升级）：同 {@link ContainerHandHeldInventoryMixin}，
 * {@code onContainerClosed} 里调 {@code HandHeldInventory.onGuiClosed} 的那一步包一层兜底。
 */
@Mixin(value = DynamicHandHeldContainer.class, remap = false)
public abstract class DynamicHandHeldContainerMixin {
    @Redirect(method = "onContainerClosed", remap = true, at = @At(value = "INVOKE", remap = false,
            target = "Lic2/core/item/tool/HandHeldInventory;onGuiClosed(Lnet/minecraft/entity/player/EntityPlayer;)V"))
    private void youran$guardedClose(HandHeldInventory base, EntityPlayer player) {
        HandHeldRescue.guardedClose(() -> base.onGuiClosed(player), e -> YouranMod.LOG.error(
                "IC2 手持物品界面关闭时出错，已接住、容器照常关闭（玩家 {}，界面 {}，容器 {}）",
                player.getName(), base.getClass().getName(), getClass().getName(), e));
    }
}
