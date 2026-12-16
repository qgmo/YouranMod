package moe.qingu.youran.compat.ic2.guard;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * IC2 机器自己改世界之前问保护插件（采矿机、高级采矿机、泵、地形转换机、核反应堆的高温效果、作物收割机）。这些机器在自己的 tick 里
 * 直接 {@code setBlockState} / {@code setBlockToAir}（收割机直接改作物架），不经过保护插件平时看的那几个事件：Sponge 会把机器 tick
 * 里的方块变化补发成事件，但不带玩家身份，Universe Guard 只拦得住其中的放置，拆掉方块、收作物都放过了。所以机器放在保护区外、
 * 作用范围跨进区里时，区里的方块照样被挖、被拆。这里在机器动手之前替它问一次（{@link ProtectionQueries#machineChangeAllowed}），
 * 不许就照机器遇到“改不了的格子”时原本的做法跳过。
 *
 * <p>以谁的身份问：IC2 的这些机器没有主人字段。Sponge 记着每一格方块是谁放的；放机器的人在线时按他问（他在那个保护区里有权限就照常干），
 * 不在线或者不知道是谁放的，按“没有玩家身份”问（保护区一般不许）。
 *
 * <p>节流：答案按“格子 + 身份”记一阵子（{@link MachineAnswerCache}，许的 {@value MachineRules#ALLOW_TTL} 毫秒、不许的
 * {@value MachineRules#DENY_TTL} 毫秒），同一格不会每 tick 都问；被拦的记日志，同一台机器一分钟最多一条。
 * 按放置者问时，保护插件在这一问里发给他的话（如 Universe Guard 的“没有权限”快捷栏提示）不发给他（{@link ReplyMute}）：
 * 机器每扫一个新格子就要问一次，不然他会一直收到提示。
 *
 * <p>只在服务端主线程、装了 Sponge 时问；没有 Sponge（单人游戏）一律照原样。目标格所在区块没加载时不问（不为此加载区块）。
 */
public final class MachineGuard {
    private static final Logger LOG = LogManager.getLogger("YouranMod");
    private static final MachineAnswerCache ANSWERS = new MachineAnswerCache(MachineRules.ALLOW_TTL, MachineRules.DENY_TTL,
            MachineRules.CACHE_CAPACITY, System::currentTimeMillis);
    private static final WarnLimiter WARNINGS = new WarnLimiter(60_000L, 256, System::currentTimeMillis);
    private static final ReplyMute REPLIES = new ReplyMute(Thread::currentThread);

    /** 正在改造的地形转换机（改造在主线程里同步做完，不会嵌套） */
    @Nullable
    private static TileEntity terraformer;
    private static boolean terraformDenied;

    private MachineGuard() {
    }

    /** 机器 {@code machine} 能不能改 {@code target} 这一格 */
    public static boolean allowChange(TileEntity machine, BlockPos target) {
        World world = machine.getWorld();
        if (!applies(world) || !world.isBlockLoaded(target)) {
            return true;
        }
        WorldServer server = (WorldServer) world;
        EntityPlayerMP actor = actor(server, machine.getPos());
        UUID actorId = actor == null ? null : actor.getUniqueID();
        int dim = world.provider.getDimension();
        Boolean known = ANSWERS.get(dim, target.getX(), target.getY(), target.getZ(), actorId);
        if (known != null) {
            return known;
        }
        boolean allowed;
        // 这一问是替放置者问的，保护插件拒绝时发给他的提示（UG 每问一格发一条快捷栏提示）不发给他，见 ReplyMute
        try (ReplyMute.Scope ignored = REPLIES.mute(actor == null ? null : actor.connection)) {
            allowed = ProtectionQueries.machineChangeAllowed(server, target, machine, actor);
        }
        ANSWERS.put(dim, target.getX(), target.getY(), target.getZ(), actorId, allowed);
        if (!allowed) {
            warn(machine, actor, dim, target);
        }
        return allowed;
    }

    /** 发给这个网络处理器（玩家）的聊天包这时要不要丢掉：正在替这个玩家问保护插件时丢（只由网络处理器的 Mixin 调用） */
    public static boolean mutesRepliesTo(Object netHandler) {
        return REPLIES.drops(netHandler);
    }

    /** 地形转换机开始一次改造（之后蓝图里的改方块都算它的） */
    public static void beginTerraform(TileEntity machine) {
        terraformer = machine;
        terraformDenied = false;
    }

    /** 地形转换机这次改造结束；返回中途有没有格子被拦 */
    public static boolean endTerraform() {
        boolean denied = terraformDenied;
        terraformer = null;
        terraformDenied = false;
        return denied;
    }

    /** 改造中的一次 {@code setBlockState}：不许就不改、返回 false（和 IC2 自己没改成时一样） */
    public static boolean terraformSet(World world, BlockPos pos, IBlockState state) {
        if (!terraformAllows(world, pos, state)) {
            return false;
        }
        return world.setBlockState(pos, state);
    }

    /** 改造中的一次 {@code setBlockToAir} */
    public static boolean terraformClear(World world, BlockPos pos) {
        if (!terraformAllows(world, pos, net.minecraft.init.Blocks.AIR.getDefaultState())) {
            return false;
        }
        return world.setBlockToAir(pos);
    }

    /** 改造中要催熟 {@code pos} 上的作物 / 树苗（会改这一格和它周围）：这一格许不许 */
    public static boolean terraformMayGrow(World world, BlockPos pos) {
        TileEntity machine = terraformer;
        if (machine == null || machine.getWorld() != world || allowChange(machine, pos)) {
            return true;
        }
        terraformDenied = true;
        return false;
    }

    private static boolean terraformAllows(World world, BlockPos pos, IBlockState state) {
        TileEntity machine = terraformer;
        if (machine == null || machine.getWorld() != world || !applies(world) || !world.isBlockLoaded(pos)) {
            return true;
        }
        IBlockState current = world.getBlockState(pos);
        if (!MachineRules.changes(current == state, current.getBlock().isAir(current, world, pos), state.getBlock().isAir(state, world, pos))) {
            return true;
        }
        if (allowChange(machine, pos)) {
            return true;
        }
        terraformDenied = true;
        return false;
    }

    /** 放机器的人，在线时 */
    @Nullable
    private static EntityPlayerMP actor(WorldServer world, BlockPos machinePos) {
        UUID creator = ProtectionQueries.creator(world, machinePos);
        if (creator == null) {
            return null;
        }
        MinecraftServer server = world.getMinecraftServer();
        return server == null ? null : server.getPlayerList().getPlayerByUUID(creator);
    }

    /** 服务端的世界、有保护插件可问、在主线程上 */
    private static boolean applies(@Nullable World world) {
        if (!(world instanceof WorldServer) || !ProtectionQueries.active()) {
            return false;
        }
        MinecraftServer server = world.getMinecraftServer();
        return server != null && server.isCallingFromMinecraftThread();
    }

    private static void warn(TileEntity machine, @Nullable EntityPlayerMP actor, int dim, BlockPos target) {
        BlockPos at = machine.getPos();
        String which = machine.getClass().getSimpleName() + ' ' + dim + ' ' + at.getX() + ' ' + at.getY() + ' ' + at.getZ();
        if (WARNINGS.tryAcquire(which, "改方块")) {
            LOG.warn("IC2 守卫：保护插件不许，{}（维度 {} ({}, {}, {})，按{}问）没有改 ({}, {}, {})，一分钟内同一台机器不再记",
                    machine.getClass().getSimpleName(), dim, at.getX(), at.getY(), at.getZ(),
                    actor == null ? "没有玩家身份" : "放置者 " + actor.getName(), target.getX(), target.getY(), target.getZ());
        }
    }
}
