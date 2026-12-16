package moe.qingu.youran.mixin.ic2;

import ic2.core.block.machine.tileentity.TileEntityAdvMiner;
import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import moe.qingu.youran.compat.ic2.guard.MachineRules;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * IC2 高级采矿机：扫描时判断“这一格能挖”（{@code canMine}），IC2 说能挖的再问保护插件（{@link MachineGuard}），不许就当不能挖，
 * 扫描照常往下一格走（和遇到过滤掉的方块一样）。IC2 自己说不能挖的（空气、流体、过滤掉的……）不问。只在专用服务端套用。
 */
@Mixin(value = TileEntityAdvMiner.class, remap = false)
public abstract class TileEntityAdvMinerMixin {
    @Inject(method = "canMine", at = @At("RETURN"), cancellable = true)
    private void youran$protection(BlockPos pos, Block block, IBlockState state, CallbackInfoReturnable<Boolean> cir) {
        // IC2 的 canMine 对空气、流体已经答“不能”，这里只剩真要挖的
        if (MachineRules.minerAsks(cir.getReturnValueZ(), false, false)
                && !MachineGuard.allowChange((TileEntityAdvMiner) (Object) this, pos)) {
            cir.setReturnValue(false);
        }
    }
}
