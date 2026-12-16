package moe.qingu.youran.compat.ic2.guard;

import ic2.api.event.ExplosionEvent;
import ic2.api.event.LaserEvent;
import ic2.core.item.tool.EntityMiningLaser;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 保护区里的 IC2 爆炸与镭射。IC2 的爆炸（炸药、粘性炸药、工业 TNT、核弹、反应堆、机器过压、镭射的爆炸模式）自己算要炸掉
 * 哪些方块，镭射束自己把方块打掉，都不经过保护插件平时看的那几个事件，保护区挡不住。IC2 在动手之前各发一个可以取消的事件
 * （{@link ExplosionEvent}、{@link LaserEvent.LaserHitsBlockEvent}），这里接住它们去问保护插件（{@link ProtectionQueries}），
 * 不许就取消：
 * <ul>
 *     <li>爆炸：事件里只有爆心、威力与最远范围，没有要炸掉的方块。按爆心 + 范围保守地问：范围内不是空气的方块
 *     （{@link GuardRules#explosionSamples}，太大的爆炸抽样）只要有一格不许，整个爆炸取消（连同对生物的伤害）；</li>
 *     <li>镭射束打到方块：问这一格，不许就取消（这一束到此为止）。</li>
 * </ul>
 * 没有 Sponge 时（单人游戏）不问、不拦。只在服务端主线程上问；没加载的区块不去看（不为此加载区块）。
 */
public final class ProtectionGuard {
    private static final Logger LOG = LogManager.getLogger("YouranMod");
    private static final WarnLimiter WARNINGS = new WarnLimiter(10_000L, 256, System::currentTimeMillis);
    private static boolean registered;

    private ProtectionGuard() {
    }

    /** 挂到 Forge 的事件总线上（装了 IC2 时调一次） */
    public static synchronized void register() {
        if (!registered) {
            registered = true;
            MinecraftForge.EVENT_BUS.register(new ProtectionGuard());
        }
    }

    @SubscribeEvent
    public void onExplosion(ExplosionEvent event) {
        World world = event.getWorld();
        if (!applies(world)) {
            return;
        }
        Entity source = event.entity;
        EntityLivingBase igniter = event.igniter;
        if (igniter == null && source instanceof EntityMiningLaser) {
            // 镭射的爆炸模式：引爆者就是开枪的人
            igniter = ((EntityMiningLaser) source).owner;
        }
        Vec3d center = event.pos;
        List<BlockPos> positions = new ArrayList<>();
        for (int[] p : GuardRules.explosionSamples(center.x, center.y, center.z, event.rangeLimit, world.getHeight(), GuardRules.MAX_EXPLOSION_SAMPLES)) {
            BlockPos pos = new BlockPos(p[0], p[1], p[2]);
            if (world.isBlockLoaded(pos) && world.getBlockState(pos).getMaterial() != Material.AIR) {
                positions.add(pos);
            }
        }
        if (!ProtectionQueries.explosionAllowed((WorldServer) world, center, (float) event.rangeLimit, source, igniter, positions)) {
            event.setCanceled(true);
            warn(igniter, "爆炸", world, new BlockPos(center));
        }
    }

    @SubscribeEvent
    public void onLaserHitsBlock(LaserEvent.LaserHitsBlockEvent event) {
        World world = event.getWorld();
        BlockPos pos = event.pos;
        if (!applies(world) || pos == null || !world.isBlockLoaded(pos) || world.getBlockState(pos).getMaterial() == Material.AIR) {
            return;
        }
        if (!ProtectionQueries.canBreak(event.owner, event.lasershot, (WorldServer) world, pos)) {
            event.setCanceled(true);
            warn(event.owner, "镭射", world, pos);
        }
    }

    /** 服务端的世界、有保护插件可问、在主线程上 */
    private static boolean applies(@Nullable World world) {
        if (!(world instanceof WorldServer) || !ProtectionQueries.active()) {
            return false;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        return server != null && server.isCallingFromMinecraftThread();
    }

    private static void warn(@Nullable EntityLivingBase who, String what, World world, BlockPos pos) {
        String name = who == null ? "（没有引爆者）" : who.getName();
        if (WARNINGS.tryAcquire(name, what)) {
            LOG.warn("IC2 守卫：保护插件不许，取消了 {} 的{}，位置 维度 {} ({}, {}, {})", name, what, world.provider.getDimension(),
                    pos.getX(), pos.getY(), pos.getZ());
        }
    }
}
