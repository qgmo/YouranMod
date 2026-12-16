package moe.qingu.youran.mixin.ic2;

import ic2.core.IC2;
import ic2.core.item.tool.HandHeldInventory;
import ic2.core.util.StackUtil;
import moe.qingu.youran.YouranMod;
import moe.qingu.youran.compat.ic2.HandHeldRescue;
import moe.qingu.youran.logic.handheld.VanishedContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * IC2 手持物品界面（工具箱、收容箱、作物分析仪、扫描仪、EU 表、升级配置的共同基类）：{@code save()} 开头，
 * 容器物品已经被别处减成 0 个时不再往下走（原来走到 {@code StackUtil.copyWithSize} 会抛“Hand held container stack vanished”，
 * 关界面的三条路上各抛一次，最后一次崩服），改成记一条警告、界面清空收尾（见 {@link HandHeldRescue}）。
 * 容器物品还在时、IC2 自己已经清空时照原来的走。只在服务端逻辑里起作用（客户端那边 IC2 的 {@code save()} 本来就直接返回）。
 */
@Mixin(value = HandHeldInventory.class, remap = false)
public abstract class HandHeldInventoryMixin {
    @Shadow
    protected ItemStack containerStack;

    @Shadow
    @Final
    protected ItemStack[] inventory;

    @Shadow
    @Final
    protected EntityPlayer player;

    @Shadow
    private boolean cleared;

    /** 已经按“容器物品没了”收过尾 */
    @Unique
    private boolean youran$vanished;

    @Inject(method = "save()V", at = @At("HEAD"), cancellable = true)
    private void youran$containerVanished(CallbackInfo ci) {
        HandHeldRescue.Outcome outcome = HandHeldRescue.onSave(IC2.platform.isSimulating(), youran$vanished, cleared,
                StackUtil.isEmpty(containerStack), containerStack, inventory,
                stack -> StackUtil.dropAsEntity(player.getEntityWorld(), player.getPosition(), stack));
        if (!outcome.handled()) {
            return;
        }
        cleared = true;
        youran$vanished = true;
        if (outcome.worthLogging()) {
            YouranMod.LOG.warn(VanishedContainer.describe(outcome.action == VanishedContainer.Action.FIRST, player.getName(),
                    getClass().getName(), outcome.slotsLeft, outcome.droppedStacks, outcome.droppedItems, outcome.savedKnown));
        }
        ci.cancel();
    }
}
