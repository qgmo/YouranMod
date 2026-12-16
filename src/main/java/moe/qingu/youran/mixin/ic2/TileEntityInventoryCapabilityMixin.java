package moe.qingu.youran.mixin.ic2;

import ic2.core.block.TileEntityInventory;
import ic2.core.block.invslot.InvSlot;
import ic2.core.block.personal.IPersonalBlock;
import moe.qingu.youran.compat.ic2.guard.PersonalInventoryRules;
import moe.qingu.youran.compat.ic2.guard.PersonalItemHandler;
import moe.qingu.youran.compat.ic2.guard.PersonalResync;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * IC2 有主人的方块实体（{@link IPersonalBlock}：个人保险箱、交易机、能量交易机）的物品栏 capability（无侧与每个面）换成
 * {@link PersonalItemHandler}：格数与 IC2 原来给的一样，不对外开放的格子读出来是空的、放不进、取不出、写不进，开放的格子照 IC2 带面的检查。
 * {@code hasCapability} 照 IC2 原样（都有）。别的 IC2 方块实体照原样。
 *
 * <p>两端都套。格数不变是为了只换服务端、客户端还是旧版时，别的模组（如匠魂合成站）在两端按 capability 搭的界面格子数仍然一样；
 * 客户端也套，是让新客户端点这些格子时的本地预判和服务端一致（放不进、取不出），少靠服务端事后纠正。
 * IC2 自己的取料、交易不走 capability（按 {@code getPrivilegedInventory} 直接用物品栏），不受影响。
 */
@Mixin(value = TileEntityInventory.class, remap = false)
public abstract class TileEntityInventoryCapabilityMixin {
    @Shadow
    @Final
    private List<InvSlot> invSlots;

    /** 按面记着给出去的接口（下标是面的序号，最后一个是无侧的），和 IC2 自己记它的接口一样 */
    @Unique
    private PersonalItemHandler[] youran$personalHandlers;

    @Inject(method = "getCapability", at = @At("HEAD"), cancellable = true)
    private void youran$getCapability(Capability<?> capability, EnumFacing facing, CallbackInfoReturnable<Object> cir) {
        if (capability != CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || !((Object) this instanceof IPersonalBlock)) {
            return;
        }
        if (youran$personalHandlers == null) {
            youran$personalHandlers = new PersonalItemHandler[EnumFacing.values().length + 1];
        }
        int index = facing == null ? youran$personalHandlers.length - 1 : facing.ordinal();
        PersonalItemHandler handler = youran$personalHandlers[index];
        if (handler == null) {
            handler = youran$createHandler(facing);
            youran$personalHandlers[index] = handler;
        }
        cir.setReturnValue(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(handler));
    }

    @Unique
    private PersonalItemHandler youran$createHandler(EnumFacing facing) {
        int[] groupSizes = new int[invSlots.size()];
        boolean[] groupOpen = new boolean[invSlots.size()];
        for (int k = 0; k < groupSizes.length; k++) {
            InvSlot slot = invSlots.get(k);
            groupSizes[k] = slot.size();
            groupOpen[k] = PersonalInventoryRules.open(slot.canInput(), slot.canOutput());
        }
        ISidedInventory inventory = (ISidedInventory) this;
        boolean[] open = PersonalItemHandler.openSlots(groupSizes, groupOpen, inventory.getSlotsForFace(facing));
        return new PersonalItemHandler(open, new SidedInvWrapper(inventory, facing),
                PersonalResync.listenerFor((TileEntity) (Object) this));
    }
}
