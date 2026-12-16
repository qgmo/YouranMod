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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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

    @Shadow
    protected abstract int getPlayerInventoryIndex();

    /**
     * 容器物品已经不在玩家身上（服务端、IC2 还没清空这个界面时）：界面当成空的，什么都取不出来。
     * 点击由容器那边的检查先拦掉（{@code HandHeldClickGuard}）；这里拦的是不经过点击、直接按物品栏接口取东西的
     * （别的模组按“打开的容器”整理 / 取物的包、插件经 Sponge 的物品栏接口）。IC2 自己保存时直接读数组，不受影响。
     */
    @Unique
    private boolean youran$sealed() {
        if (cleared || !IC2.platform.isSimulating()) {
            return false;
        }
        return VanishedContainer.sealed(true, containerStack != null && getPlayerInventoryIndex() >= -1);
    }

    // 这三个是原版物品栏接口的方法：开发环境里叫前一个名字，服务器上（SRG 名）叫后一个；注解处理器在 IC2 这个类上
    // 查不到它们的映射，所以两个名字都写上，打上其中一个就行
    @Inject(method = {"getStackInSlot(I)Lnet/minecraft/item/ItemStack;", "func_70301_a(I)Lnet/minecraft/item/ItemStack;"}, at = @At("HEAD"), cancellable = true)
    private void youran$sealedGet(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (youran$sealed()) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = {"decrStackSize(II)Lnet/minecraft/item/ItemStack;", "func_70298_a(II)Lnet/minecraft/item/ItemStack;"}, at = @At("HEAD"), cancellable = true)
    private void youran$sealedTake(int slot, int amount, CallbackInfoReturnable<ItemStack> cir) {
        if (youran$sealed()) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = {"removeStackFromSlot(I)Lnet/minecraft/item/ItemStack;", "func_70304_b(I)Lnet/minecraft/item/ItemStack;"}, at = @At("HEAD"), cancellable = true)
    private void youran$sealedRemove(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (youran$sealed()) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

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
