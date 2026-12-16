package moe.qingu.youran.mixin.ic2;

import ic2.core.Platform;
import ic2.core.network.GrowingBuffer;
import ic2.core.network.NetworkManager;
import ic2.core.network.SubPacketType;
import moe.qingu.youran.compat.ic2.guard.PacketGuard;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * IC2 的网络层，服务端收客户端的包这一头（{@link PacketGuard}）：
 * <ul>
 *     <li>收包入口 {@code onPacket} 的最前面：先预检，没过的包不交给 IC2 解码。这个方法只有服务端那个实例会处理
 *     （IC2 自己按类判断，客户端的子类不处理），这里照同样的条件判断，客户端收服务端的包不经过预检；</li>
 *     <li>解码完、把要做的事交给主线程的地方（{@code requestTick}）：裹一层，记下是哪个玩家发的。
 *     {@code onCommonPacketData} 客户端也用（那时 {@code simulating} 为假），原样放过。</li>
 * </ul>
 */
@Mixin(value = NetworkManager.class, remap = false)
public abstract class NetworkManagerMixin {
    @Inject(method = "onPacket", at = @At("HEAD"), cancellable = true)
    private void youran$scanInbound(FMLNetworkEvent.ServerCustomPacketEvent event, CallbackInfo ci) {
        Object self = this;
        if (self.getClass() == NetworkManager.class && !PacketGuard.acceptInbound(event)) {
            ci.cancel();
        }
    }

    @Redirect(method = "onPacketData", at = @At(value = "INVOKE", target = "Lic2/core/Platform;requestTick(ZLjava/lang/Runnable;)V"))
    private void youran$serverTask(Platform platform, boolean simulating, Runnable task, GrowingBuffer is, EntityPlayer player) {
        platform.requestTick(simulating, PacketGuard.wrap(task, simulating, player));
    }

    @Redirect(method = "onCommonPacketData", at = @At(value = "INVOKE", target = "Lic2/core/Platform;requestTick(ZLjava/lang/Runnable;)V"))
    private void youran$commonTask(Platform platform, boolean simulating, Runnable task, SubPacketType packetType, boolean side, GrowingBuffer is,
                                   EntityPlayer player) {
        platform.requestTick(simulating, PacketGuard.wrap(task, simulating, player));
    }
}
