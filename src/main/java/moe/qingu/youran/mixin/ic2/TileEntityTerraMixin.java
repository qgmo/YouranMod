package moe.qingu.youran.mixin.ic2;

import ic2.api.item.ITerraformingBP;
import ic2.core.block.machine.tileentity.TileEntityTerra;
import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import moe.qingu.youran.compat.ic2.guard.MachineRules;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * IC2 地形转换机：每次改造（蓝图的 {@code terraform}）前后登记“正在改造的是这台”（{@link MachineGuard#beginTerraform}），
 * 蓝图里每一次改方块（{@code Tfbp*Mixin} 与这里的 {@code switchGround}）都先问保护插件，不许的那一格不改；
 * 这次改造中有格子被拦，就照 IC2 改造失败处理（少耗电、换个随机位置再试），免得一直围着保护区打转。只在专用服务端套用。
 */
@Mixin(value = TileEntityTerra.class, remap = false)
public abstract class TileEntityTerraMixin {
    @Redirect(method = "updateEntityServer", at = @At(value = "INVOKE",
            target = "Lic2/api/item/ITerraformingBP;terraform(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Z"))
    private boolean youran$guardedTerraform(ITerraformingBP blueprint, ItemStack stack, World world, BlockPos pos) {
        MachineGuard.beginTerraform((TileEntityTerra) (Object) this);
        boolean done = false;
        boolean denied;
        try {
            done = blueprint.terraform(stack, world, pos);
        } finally {
            denied = MachineGuard.endTerraform();
        }
        return MachineRules.terraformSucceeded(done, denied);
    }

    // 蓝图把一整列的沙子 / 泥土换掉时用的公共方法
    @Redirect(method = "switchGround", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"))
    private static boolean youran$switchGround(World world, BlockPos pos, IBlockState state) {
        return MachineGuard.terraformSet(world, pos, state);
    }
}
