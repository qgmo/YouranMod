package moe.qingu.youran.mixin.ic2;

import ic2.core.block.machine.tileentity.TileEntityPump;
import ic2.core.util.LiquidUtil;
import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * IC2 泵：从世界里抽一格流体（{@code LiquidUtil.drainBlock}，抽完把那一格改成空气）之前问保护插件（{@link MachineGuard}），
 * 不许就当那里抽不到（和流体抽不动时一样，泵不干活）。泵每 tick 先模拟一次再真抽，两次都经过这里，答案有缓存。
 * 从相邻的储罐抽（{@code drainTile}）不改世界，不管。只在专用服务端套用。
 */
@Mixin(value = TileEntityPump.class, remap = false)
public abstract class TileEntityPumpMixin {
    @Redirect(method = "pump", at = @At(value = "INVOKE",
            target = "Lic2/core/util/LiquidUtil;drainBlock(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Z)Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack youran$protection(World world, BlockPos pos, boolean simulate) {
        if (!MachineGuard.allowChange((TileEntityPump) (Object) this, pos)) {
            return null;
        }
        return LiquidUtil.drainBlock(world, pos, simulate);
    }
}
