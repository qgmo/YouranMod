package moe.qingu.youran.mixin.ic2;

import ic2.core.block.TileEntityInventory;
import ic2.core.block.invslot.InvSlot;
import ic2.core.block.personal.IPersonalBlock;
import moe.qingu.youran.compat.ic2.guard.PersonalInventoryRules;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * IC2 有主人的方块实体（{@link IPersonalBlock}）被别的模组直接当原版物品栏用时（拿不到 capability 就退回去直接调
 * {@code getStackInSlot} / {@code decrStackSize} / {@code setInventorySlotContents} 的，如 RFTools 存储扫描器取物），
 * 不对外开放的格子（保险箱的内容、交易机的要价与出价、能量交易机的要价与升级）读出来是空的、取不出、写不进；
 * 对外开放的格子照原样（{@link PersonalInventoryRules}）。别的 IC2 方块实体照原样。
 *
 * <p>IC2 自己不受影响：界面的格子（{@code SlotInvSlot}）直接读写 {@code InvSlot}，不走这几个方法；交易机取料、付款按
 * {@code getPrivilegedInventory(主人)} 走，主人的保险箱给的是直接读写 {@code InvSlot} 的包装，别人的只碰对外开放的格子；
 * 比较器、掉落、扳手拆下都直接读 {@code InvSlot}。只在专用服务端套用。
 */
@Mixin(value = TileEntityInventory.class, remap = false)
public abstract class TileEntityInventoryPersonalMixin {
    @Shadow
    private InvSlot getInventorySlot(int extIndex) {
        throw new AssertionError();
    }

    /** 有主人的方块实体上的这一格（下标越界时为 null，照原样处理） */
    @Unique
    private InvSlot youran$personalSlot(int index) {
        return (Object) this instanceof IPersonalBlock ? getInventorySlot(index) : null;
    }

    // 这几个是原版物品栏接口的方法：开发环境里叫前一个名字，服务器上（SRG 名）叫后一个；注解处理器在 IC2 这个类上
    // 查不到它们的映射，所以两个名字都写上，打上其中一个就行
    @Inject(method = {"getStackInSlot(I)Lnet/minecraft/item/ItemStack;", "func_70301_a(I)Lnet/minecraft/item/ItemStack;"}, at = @At("HEAD"), cancellable = true)
    private void youran$read(int index, CallbackInfoReturnable<ItemStack> cir) {
        InvSlot slot = youran$personalSlot(index);
        if (slot != null && !PersonalInventoryRules.canRead(slot.canInput(), slot.canOutput())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = {"decrStackSize(II)Lnet/minecraft/item/ItemStack;", "func_70298_a(II)Lnet/minecraft/item/ItemStack;"}, at = @At("HEAD"), cancellable = true)
    private void youran$take(int index, int amount, CallbackInfoReturnable<ItemStack> cir) {
        InvSlot slot = youran$personalSlot(index);
        if (slot != null && !PersonalInventoryRules.canTake(slot.canInput(), slot.canOutput())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = {"removeStackFromSlot(I)Lnet/minecraft/item/ItemStack;", "func_70304_b(I)Lnet/minecraft/item/ItemStack;"}, at = @At("HEAD"), cancellable = true)
    private void youran$remove(int index, CallbackInfoReturnable<ItemStack> cir) {
        InvSlot slot = youran$personalSlot(index);
        if (slot != null && !PersonalInventoryRules.canTake(slot.canInput(), slot.canOutput())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = {"setInventorySlotContents(ILnet/minecraft/item/ItemStack;)V", "func_70299_a(ILnet/minecraft/item/ItemStack;)V"}, at = @At("HEAD"), cancellable = true)
    private void youran$write(int index, ItemStack stack, CallbackInfo ci) {
        InvSlot slot = youran$personalSlot(index);
        if (slot != null && !PersonalInventoryRules.canWrite(slot.canInput(), slot.canOutput())) {
            ci.cancel();
        }
    }
}
