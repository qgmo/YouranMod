package moe.qingu.youran.mixin.ic2;

import ic2.core.network.IPlayerItemDataListener;
import moe.qingu.youran.compat.ic2.guard.PacketGuard;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 处理“物品附带数据”包的那个任务（IC2 网络层里的匿名类，客户端也用）：服务端交给物品之前先核对数据的形状
 * （{@link PacketGuard#allowItemData}）。
 */
@Mixin(targets = "ic2.core.network.NetworkManager$5", remap = false)
public abstract class ItemDataTaskMixin {
    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Lic2/core/network/IPlayerItemDataListener;onPlayerItemNetworkData(Lnet/minecraft/entity/player/EntityPlayer;I[Ljava/lang/Object;)V"))
    private void youran$guard(IPlayerItemDataListener listener, EntityPlayer player, int slot, Object[] data) {
        if (PacketGuard.allowItemData(listener, player, data)) {
            listener.onPlayerItemNetworkData(player, slot, data);
        }
    }
}
