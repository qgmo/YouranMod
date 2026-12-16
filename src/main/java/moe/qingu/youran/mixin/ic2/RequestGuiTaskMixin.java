package moe.qingu.youran.mixin.ic2;

import ic2.core.IHasGui;
import ic2.core.Platform;
import moe.qingu.youran.compat.ic2.guard.PacketGuard;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 服务端处理“要求打开界面”包的那个任务（IC2 网络层里的匿名类）：打开之前先问守卫（{@link PacketGuard#allowOpenGui}）。
 * 两处都管：包里指定方块的，和打开手里物品的界面的。
 */
@Mixin(targets = "ic2.core.network.NetworkManager$4", remap = false)
public abstract class RequestGuiTaskMixin {
    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Lic2/core/Platform;launchGui(Lnet/minecraft/entity/player/EntityPlayer;Lic2/core/IHasGui;)Z"))
    private boolean youran$guard(Platform platform, EntityPlayer player, IHasGui gui) {
        return PacketGuard.allowOpenGui(player, gui) && platform.launchGui(player, gui);
    }
}
