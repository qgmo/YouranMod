package moe.qingu.youran.mixin.ic2;

import ic2.api.network.INetworkClientTileEntityEventListener;
import moe.qingu.youran.compat.ic2.guard.PacketGuard;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 服务端处理“界面按钮事件”包的那个任务（IC2 网络层里的匿名类）：交给机器之前先问守卫，
 * 玩家没开着这台机器的界面就不交（{@link PacketGuard#allowTileEvent}）。
 */
@Mixin(targets = "ic2.core.network.NetworkManager$3", remap = false)
public abstract class TileEventTaskMixin {
    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Lic2/api/network/INetworkClientTileEntityEventListener;onNetworkEvent(Lnet/minecraft/entity/player/EntityPlayer;I)V"))
    private void youran$guard(INetworkClientTileEntityEventListener listener, EntityPlayer player, int event) {
        if (PacketGuard.allowTileEvent(listener, player)) {
            listener.onNetworkEvent(player, event);
        }
    }
}
