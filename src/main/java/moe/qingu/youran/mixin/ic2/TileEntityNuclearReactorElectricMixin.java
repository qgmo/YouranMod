package moe.qingu.youran.mixin.ic2;

import ic2.core.block.reactor.tileentity.TileEntityNuclearReactorElectric;
import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * IC2 核反应堆过热时的高温效果（{@code calculateHeatEffects}：在周围 2 格内随机点火、把石头烧成岩浆、把水烤干）：改方块之前问保护插件
 * （{@link MachineGuard}），不许的那一格不改。反应堆炸了的那次爆炸另有爆炸守卫管。只在专用服务端套用。
 */
@Mixin(value = TileEntityNuclearReactorElectric.class, remap = false)
public abstract class TileEntityNuclearReactorElectricMixin {
    @Redirect(method = "calculateHeatEffects", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private boolean youran$heatSet(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.allowChange((TileEntityNuclearReactorElectric) (Object) this, pos) && world.setBlockState(pos, state);
    }

    @Redirect(method = "calculateHeatEffects", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockToAir(Lnet/minecraft/util/math/BlockPos;)Z"))
    private boolean youran$heatClear(World world, BlockPos pos) {
        return MachineGuard.allowChange((TileEntityNuclearReactorElectric) (Object) this, pos) && world.setBlockToAir(pos);
    }
}
