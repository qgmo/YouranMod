package moe.qingu.youran.mixin.ic2;

import ic2.core.block.machine.tileentity.TileEntityCropHarvester;
import ic2.core.crop.TileEntityCrop;
import moe.qingu.youran.compat.ic2.guard.MachineGuard;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * IC2 作物收割机：收割周围 9×9×3 里的作物（把作物架上的作物收成产物、作物退回初始大小）之前问保护插件（{@link MachineGuard}），
 * 不许就不收这一株，扫描照常往下走。只在专用服务端套用。
 */
@Mixin(value = TileEntityCropHarvester.class, remap = false)
public abstract class TileEntityCropHarvesterMixin {
    @Redirect(method = "scan", at = @At(value = "INVOKE", target = "Lic2/core/crop/TileEntityCrop;performHarvest()Ljava/util/List;"))
    private List<ItemStack> youran$protection(TileEntityCrop crop) {
        if (!MachineGuard.allowChange((TileEntityCropHarvester) (Object) this, crop.getPos())) {
            return null;
        }
        return crop.performHarvest();
    }
}
