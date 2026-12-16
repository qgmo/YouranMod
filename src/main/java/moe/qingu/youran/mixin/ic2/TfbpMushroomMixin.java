package moe.qingu.youran.mixin.ic2;

import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * IC2 地形转换机的蘑菇蓝图：改方块之前问保护插件（{@link MachineGuard#terraformSet}），不许的格子不改。
 * 只在地形转换机改造时起作用（见 {@code TileEntityTerraMixin}），只在专用服务端套用。
 */
@Mixin(targets = "ic2.core.item.tfbp.Mushroom", remap = false)
public abstract class TfbpMushroomMixin {
    @Redirect(method = "growBlockWithDependancy", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private static boolean youran$growBlockWithDependancySet(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.terraformSet(world, pos, state);
    }

    @Redirect(method = "growBlockWithDependancy", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockToAir(Lnet/minecraft/util/math/BlockPos;)Z"))
    private static boolean youran$growBlockWithDependancyClear(World world, BlockPos pos) {
        return MachineGuard.terraformClear(world, pos);
    }
}
