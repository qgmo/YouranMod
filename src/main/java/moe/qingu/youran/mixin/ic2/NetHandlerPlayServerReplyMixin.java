package moe.qingu.youran.mixin.ic2;

import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * IC2 机器替放置者问保护插件的那一下里，插件发给放置者的聊天包（含快捷栏提示）不发（{@link MachineGuard#mutesRepliesTo}）。
 * 别的时候、别的包照原样。只在专用服务端套用。
 */
@Mixin(NetHandlerPlayServer.class)
public abstract class NetHandlerPlayServerReplyMixin {
    @Inject(method = "sendPacket", at = @At("HEAD"), cancellable = true)
    private void youran$muteGuardReplies(Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof SPacketChat && MachineGuard.mutesRepliesTo(this)) {
            ci.cancel();
        }
    }
}
