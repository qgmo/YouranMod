package moe.qingu.youran.mixin.ic2;

import ic2.core.block.TileEntityInventory;
import ic2.core.block.invslot.InvSlot;
import ic2.core.block.personal.IPersonalBlock;
import moe.qingu.youran.compat.ic2.guard.PersonalInventoryRules;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * IC2 有主人的方块实体（{@link IPersonalBlock}：个人保险箱、交易机、能量交易机）的物品栏 capability：无侧的不给，
 * 没有一格对外开放的（个人保险箱）带面的也不给（{@link PersonalInventoryRules#exposeItemHandler}）；
 * {@code hasCapability} 与 {@code getCapability} 一致。别的 IC2 方块实体照原样。
 *
 * <p>两端都套：别的模组（如匠魂合成站）在两端各按 capability 搭自己的界面，两端答得不一样，界面的格子就对不上。
 * IC2 自己的取料、交易不走 capability（按 {@code getPrivilegedInventory} 直接用物品栏），不受影响。
 */
@Mixin(value = TileEntityInventory.class, remap = false)
public abstract class TileEntityInventoryCapabilityMixin {
    @Shadow
    @Final
    private List<InvSlot> invSlots;

    @Unique
    private boolean youran$hidesItemHandler(Capability<?> capability, EnumFacing facing) {
        if (capability != CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || !((Object) this instanceof IPersonalBlock)) {
            return false;
        }
        boolean anyOpen = false;
        for (InvSlot slot : invSlots) {
            if (PersonalInventoryRules.open(slot.canInput(), slot.canOutput())) {
                anyOpen = true;
                break;
            }
        }
        return !PersonalInventoryRules.exposeItemHandler(facing == null, anyOpen);
    }

    @Inject(method = "hasCapability", at = @At("HEAD"), cancellable = true)
    private void youran$hasCapability(Capability<?> capability, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        if (youran$hidesItemHandler(capability, facing)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getCapability", at = @At("HEAD"), cancellable = true)
    private void youran$getCapability(Capability<?> capability, EnumFacing facing, CallbackInfoReturnable<Object> cir) {
        if (youran$hidesItemHandler(capability, facing)) {
            cir.setReturnValue(null);
        }
    }
}
