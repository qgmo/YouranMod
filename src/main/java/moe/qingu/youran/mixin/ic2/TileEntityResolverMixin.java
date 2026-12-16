package moe.qingu.youran.mixin.ic2;

import moe.qingu.youran.compat.ic2.guard.PacketGuard;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * IC2 包里“维度 + 坐标”换成方块实体的地方（解码器里延后到主线程才取的那个值）：服务端的世界里目标区块没加载时当作没有，
 * 不因为一个包去加载或生成区块（{@link PacketGuard#resolveTile}）。客户端的世界照原样取。
 */
@Mixin(targets = "ic2.core.network.DataEncoder$4", remap = false)
public abstract class TileEntityResolverMixin {
    @Redirect(method = "get()Lnet/minecraft/tileentity/TileEntity;", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;getTileEntity(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/tileentity/TileEntity;"))
    private TileEntity youran$loadedOnly(World world, BlockPos pos) {
        return PacketGuard.resolveTile(world, pos);
    }
}
