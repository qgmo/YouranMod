package moe.qingu.youran.compat.ic2.guard;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 问保护插件（仅服务端主线程）。有 SpongeForge 时由 {@link SpongeQueries} 发 Sponge 事件去问；没有 Sponge 时
 * （单人游戏、纯 Forge）一律答“许”——那时没有保护插件，IC2 照原样。Sponge 是可选的：没有它时 {@link SpongeQueries} 不会被加载。
 *
 * <p>问的过程出错时：打开界面按“不许”（宁可少开一次界面）；爆炸、镭射与机器改方块按“许”（宁可照原样，不让全服的炸药、镭射枪、机器失灵），
 * 各记一次日志。
 */
public final class ProtectionQueries {
    private static final Logger LOG = LogManager.getLogger("YouranMod");
    private static boolean warnedInteract;
    private static boolean warnedBreak;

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

    /**
     * 镭射束能不能打掉这一格。{@code owner} 是玩家时照玩家挖这一格去问；不是玩家（没有身份）时照一次只波及这一格的爆炸去问。
     */
    public static boolean canBreak(@Nullable EntityLivingBase owner, @Nullable Entity shot, WorldServer world, BlockPos pos) {
        if (!SpongeHolder.LOADED) {
            return true;
        }
        try {
            if (owner instanceof EntityPlayerMP) {
                return SpongeQueries.canBreak(world, pos, (EntityPlayerMP) owner, shot);
            }
            return SpongeQueries.explosionAllowed(world, new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 0.0F, shot, owner,
                    Collections.singletonList(pos));
        } catch (RuntimeException | LinkageError e) {
            warnBreak(e);
            return true;
        }
    }

    /** 一次爆炸能不能波及这些方块（有一格不许就是不许） */
    public static boolean explosionAllowed(WorldServer world, Vec3d center, float radius, @Nullable Entity source,
                                           @Nullable EntityLivingBase igniter, List<BlockPos> positions) {
        if (!SpongeHolder.LOADED || positions.isEmpty()) {
            return true;
        }
        try {
            return SpongeQueries.explosionAllowed(world, center, radius, source, igniter, positions);
        } catch (RuntimeException | LinkageError e) {
            warnBreak(e);
            return true;
        }
    }

    /** Sponge 记着的“这一格方块是谁放的”；不知道时为 null */
    @Nullable
    public static UUID creator(WorldServer world, BlockPos pos) {
        if (!SpongeHolder.LOADED) {
            return null;
        }
        try {
            return SpongeQueries.creator(world, pos);
        } catch (RuntimeException | LinkageError e) {
            warnBreak(e);
            return null;
        }
    }

    /**
     * 机器能不能改这一格（拆、放、换都算）。{@code actor} 是放机器的人（在线时），按他问；为 null 时按没有玩家身份问。
     * 出错时按“许”（同爆炸与镭射：宁可照原样，不让全服的机器停下）。
     */
    public static boolean machineChangeAllowed(WorldServer world, BlockPos target, TileEntity machine, @Nullable EntityPlayerMP actor) {
        if (!SpongeHolder.LOADED) {
            return true;
        }
        try {
            return SpongeQueries.machineChange(world, target, machine, actor);
        } catch (RuntimeException | LinkageError e) {
            warnBreak(e);
            return true;
        }
    }

    private static void warnBreak(Throwable e) {
        if (!warnedBreak) {
            warnedBreak = true;
            LOG.error("IC2 守卫：问保护插件（破坏）出错，按许处理，保护区里的 IC2 炸药、镭射与机器这时拦不住（只记这一次）", e);
        }
    }

    private static final class SpongeHolder {
        static final boolean LOADED = Loader.isModLoaded("sponge");
    }
}
