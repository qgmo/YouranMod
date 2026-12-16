package moe.qingu.youran.mixin.ic2;

import ic2.core.item.tool.HandHeldInventory;
import ic2.core.item.upgrade.HandHeldAdvancedUpgrade;
import ic2.core.item.upgrade.NbtSettings;
import moe.qingu.youran.YouranMod;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * IC2 高级弹出 / 高级抽入升级的手持界面：{@code nbt}（按不按物品数据比较的设置）是客户端能改的字段，IC2 收到空值也照写；
 * 之后 {@code save()} 里 {@code this.nbt.enabled()} 空指针，关界面时抛、玩家断线清理里抛出来就是崩服。
 * {@code save()} 开头发现是空的就当成“忽略”（{@code IGNORED}，新升级的默认值）并记一条警告。
 */
@Mixin(value = HandHeldAdvancedUpgrade.class, remap = false)
public abstract class HandHeldAdvancedUpgradeMixin extends HandHeldInventory {
    /** 只为能编译（继承目标类的父类，好用它的 {@code player}）；Mixin 不会用到这个构造函数 */
    private HandHeldAdvancedUpgradeMixin(EntityPlayer player, ItemStack containerStack) {
        super(player, containerStack, 0);
    }

    @Shadow
    protected NbtSettings nbt;

    @Inject(method = "save()V", at = @At("HEAD"))
    private void youran$nbtSettingNotNull(CallbackInfo ci) {
        if (nbt == null) {
            nbt = NbtSettings.IGNORED;
            YouranMod.LOG.warn("IC2 高级升级界面的数据比较设置是空的（客户端发来的空值），按“忽略”保存：玩家 {}",
                    player == null ? "?" : player.getName());
        }
    }
}
