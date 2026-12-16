package moe.qingu.youran.mixin.ic2;

import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * IC2 地形转换机的绿化蓝图：改方块之前问保护插件（{@link MachineGuard#terraformSet}），不许的格子不改。
 * 只在地形转换机改造时起作用（见 {@code TileEntityTerraMixin}），只在专用服务端套用。
 */
@Mixin(targets = "ic2.core.item.tfbp.Cultivation", remap = false)
public abstract class TfbpCultivationMixin {
    @Redirect(method = "terraform", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private boolean youran$terraformSet(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.terraformSet(world, pos, state);
    }

    @Redirect(method = "growPlantsOn", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private static boolean youran$growPlantsOnSet(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.terraformSet(world, pos, state);
    }
}
