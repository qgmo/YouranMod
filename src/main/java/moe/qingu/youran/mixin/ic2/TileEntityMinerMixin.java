package moe.qingu.youran.mixin.ic2;

import ic2.core.block.machine.tileentity.TileEntityMiner;
import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import moe.qingu.youran.compat.ic2.guard.MachineRules;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.IFluidBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * IC2 采矿机：判断“这一格能挖”（{@code canMine}）时，IC2 说能挖的再问保护插件（{@link MachineGuard}），不许就当不能挖——
 * 和遇到基岩、箱子一样，横向找矿时跳过这一格，往下钻时停在这里。挖一格要几十到几百个 tick、每 tick 都判断一次，答案有缓存。
 * 流体格交给泵（{@code TileEntityPumpMixin}）。只在专用服务端套用。
 */
@Mixin(value = TileEntityMiner.class, remap = false)
public abstract class TileEntityMinerMixin {
    @Inject(method = "canMine", at = @At("RETURN"), cancellable = true)
    private void youran$protection(BlockPos target, IBlockState state, CallbackInfoReturnable<Boolean> cir) {
        TileEntityMiner self = (TileEntityMiner) (Object) this;
        Block block = state.getBlock();
        boolean liquid = block instanceof BlockLiquid || block instanceof IFluidBlock;
        if (MachineRules.minerAsks(cir.getReturnValueZ(), block.isAir(state, self.getWorld(), target), liquid)
                && !MachineGuard.allowChange(self, target)) {
            cir.setReturnValue(false);
        }
    }
}
