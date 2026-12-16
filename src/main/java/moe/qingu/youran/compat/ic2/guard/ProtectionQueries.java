package moe.qingu.youran.compat.ic2.guard;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 问保护插件（仅服务端主线程）。有 SpongeForge 时由 {@link SpongeQueries} 发 Sponge 事件去问；没有 Sponge 时
 * （单人游戏、纯 Forge）一律答“许”——那时没有保护插件，IC2 照原样。Sponge 是可选的：没有它时 {@link SpongeQueries} 不会被加载。
 *
 * <p>问的过程出错时按“不许”处理（宁可少开一次界面），记一次日志。
 */
public final class ProtectionQueries {
    private static final Logger LOG = LogManager.getLogger("YouranMod");
    private static boolean warnedInteract;

    private ProtectionQueries() {
    }

    public static boolean active() {
        return SpongeHolder.LOADED;
    }

    /** 玩家能不能像右键那样用这一格的方块 */
    public static boolean canInteract(EntityPlayerMP player, WorldServer world, BlockPos pos) {
        if (!SpongeHolder.LOADED) {
            return true;
        }
        try {
            return SpongeQueries.canInteract(world, pos, player);
        } catch (RuntimeException | LinkageError e) {
            if (!warnedInteract) {
                warnedInteract = true;
                LOG.error("IC2 守卫：问保护插件（交互）出错，按不许处理（只记这一次）", e);
            }
            return false;
        }
    }

    private static final class SpongeHolder {
        static final boolean LOADED = Loader.isModLoaded("sponge");
    }
}
