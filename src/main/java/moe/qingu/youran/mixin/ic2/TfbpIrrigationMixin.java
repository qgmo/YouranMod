package moe.qingu.youran.mixin.ic2;

import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import net.minecraft.block.IGrowable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Random;

/**
 * IC2 地形转换机的灌溉蓝图：改方块之前问保护插件（{@link MachineGuard#terraformSet}），不许的格子不改；催熟作物、树苗之前问那一格
 * （{@link MachineGuard#terraformMayGrow}），不许就不催。
 * 只在地形转换机改造时起作用（见 {@code TileEntityTerraMixin}），只在专用服务端套用。
 */
@Mixin(targets = "ic2.core.item.tfbp.Irrigation", remap = false)
public abstract class TfbpIrrigationMixin {
    @Redirect(method = "terraform", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private boolean youran$terraformSet(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.terraformSet(world, pos, state);
    }

    @Redirect(method = "terraform", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockToAir(Lnet/minecraft/util/math/BlockPos;)Z"))
    private boolean youran$terraformClear(World world, BlockPos pos) {
        return MachineGuard.terraformClear(world, pos);
    }

    @Redirect(method = "createLeaves", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private static boolean youran$createLeavesSet(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.terraformSet(world, pos, state);
    }

    @Redirect(method = "spreadGrass", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private static boolean youran$spreadGrassSet(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.terraformSet(world, pos, state);
    }

    @Redirect(method = "terraform", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/block/IGrowable;grow(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)V"))
    private void youran$grow(IGrowable growable, World world, Random random, BlockPos pos, IBlockState state) {
        if (MachineGuard.terraformMayGrow(world, pos)) {
            growable.grow(world, random, pos, state);
        }
    }
}
