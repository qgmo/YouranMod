package moe.qingu.youran.mixin.ic2;

import ic2.core.util.ReflectionUtil;
import moe.qingu.youran.compat.ic2.guard.PacketGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 处理“改字段”包的三个任务（IC2 网络层里的匿名类：改界面的字段、改手持物品界面的字段、改机器的字段）：
 * 写之前先问守卫（{@link PacketGuard#allowFieldWrite}）。前两个客户端也用（服务端同步给客户端的值），那时守卫直接放行。
 */
@Mixin(targets = {"ic2.core.network.NetworkManager$6", "ic2.core.network.NetworkManager$8", "ic2.core.network.NetworkManager$9"}, remap = false)
public abstract class FieldWriteTaskMixin {
    @Redirect(method = "run", at = @At(value = "INVOKE",
            target = "Lic2/core/util/ReflectionUtil;setValueRecursive(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)Z"))
    private boolean youran$guard(Object target, String fieldName, Object value) {
        return PacketGuard.allowFieldWrite(target, fieldName, value) && ReflectionUtil.setValueRecursive(target, fieldName, value);
    }
}
