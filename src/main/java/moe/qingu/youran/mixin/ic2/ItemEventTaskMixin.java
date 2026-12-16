package moe.qingu.youran.mixin.ic2;

import ic2.api.network.INetworkItemEventListener;
import moe.qingu.youran.compat.ic2.guard.PacketGuard;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 服务端处理“物品事件”包的那个任务（IC2 网络层里的匿名类）：包里的物品是客户端给的，交给物品之前先核对玩家手里确实拿着
 * 这种物品（{@link PacketGuard#allowItemEvent}）。
 */
@Mixin(targets = "ic2.core.network.NetworkManager$1", remap = false)
public abstract class ItemEventTaskMixin {
    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Lic2/api/network/INetworkItemEventListener;onNetworkEvent(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;I)V"))
    private void youran$guard(INetworkItemEventListener listener, ItemStack stack, EntityPlayer player, int event) {
        if (PacketGuard.allowItemEvent(stack, player)) {
            listener.onNetworkEvent(stack, player, event);
        }
    }
}
