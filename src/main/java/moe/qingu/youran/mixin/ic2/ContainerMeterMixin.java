package moe.qingu.youran.mixin.ic2;

import ic2.core.item.tool.ContainerMeter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * IC2 电能表界面：{@code mode}（量什么）是客户端能改的字段，IC2 收到空值也照写，之后每 tick 的
 * {@code detectAndSendChanges} 里 {@code switch (mode)} 空指针（在玩家自己的 tick 里，结果是把这个玩家踢掉）。
 * 开头发现是空的就改回默认的“输入能量”。
 */
@Mixin(value = ContainerMeter.class, remap = false)
public abstract class ContainerMeterMixin {
    @Shadow
    private ContainerMeter.Mode mode;

    @Inject(method = "detectAndSendChanges", remap = true, at = @At("HEAD"))
    private void youran$modeNotNull(CallbackInfo ci) {
        if (mode == null) {
            mode = ContainerMeter.Mode.EnergyIn;
        }
    }
}
