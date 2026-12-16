package moe.qingu.youran.compat.ic2.guard;

import ic2.core.ContainerBase;
import ic2.core.IHasGui;
import ic2.core.block.personal.IPersonalBlock;
import ic2.core.item.tool.ItemObscurator;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.lang.reflect.Field;

/**
 * 客户端发给服务端的 IC2 包的守卫（由 {@code mixin.ic2} 里的几个 Mixin 调用）。IC2 自己的网络层只核对窗口号一类的东西，
 * 这里补上其余的：
 * <ol>
 *     <li>收包时（网络线程，IC2 解码之前）：{@link PacketScanner} 预检，没过就丢掉这个包并断开发包的连接；</li>
 *     <li>包里指到的方块实体：区块没加载就当没有（不因为一个包去加载或生成区块）；</li>
 *     <li>界面按钮事件、改机器的字段：玩家得正开着这台机器的界面；</li>
 *     <li>要求打开界面：同一个世界、8 格内、活着且不是旁观；个人方块要有权限；像右键这个方块一样过一遍出生点保护与保护插件；</li>
 *     <li>改字段（机器、界面、手持物品界面）：值得合字段声明的类型（{@link FieldValueRules}）；</li>
 *     <li>物品事件：玩家手里得拿着这种物品；伪装器的附带数据：形状得对。</li>
 * </ol>
 * 2～6 在主线程、IC2 自己动手之前查，没过就不做这一下（不断开连接：界面刚关掉时晚到的包也会走到这里），
 * 记一条日志，同一个玩家同一种原因 10 秒最多一条。只管服务端收到的包：客户端一侧（含单人游戏里的客户端线程）
 * 没有“发包的玩家”，各项检查都直接放行。
 */
public final class PacketGuard {
    private static final Logger LOG = LogManager.getLogger("YouranMod");
    /** 预检没过时断开连接给的理由：同 IC2 自己解码出错时 FML 给的那句 */
    private static final String DISCONNECT_REASON = "A fatal error has occurred, this connection is terminated";
    private static final WarnLimiter WARNINGS = new WarnLimiter(10_000L, 1024, System::currentTimeMillis);
    /** 网络线程上正在收的包是哪种（{@link #acceptInbound} 记下，{@link #wrap} 取用） */
    private static final ThreadLocal<String> INBOUND_TYPE = new ThreadLocal<>();
    /** 正在执行的任务是替谁的哪种包做的（只在 {@link SenderTask} 运行期间、在运行它的那个线程上有值） */
    private static final ThreadLocal<SenderTask> CURRENT = new ThreadLocal<>();

    private PacketGuard() {
    }

    // ---- 收包（网络线程）----

    /**
     * IC2 的服务端收包入口的最前面：预检。通过返回 true；没过返回 false（调用方不再交给 IC2），
     * 这时包已经释放、连接不再读入，并排了一个主线程任务去断开它。
     */
    public static boolean acceptInbound(FMLNetworkEvent.ServerCustomPacketEvent event) {
        ByteBuf payload = event.getPacket().payload();
        int length = payload.readableBytes();
        PacketScanner.Violation violation;
        int first = 0;
        if (length > PacketScanner.MAX_PAYLOAD) {
            violation = PacketScanner.scan(new byte[0], 0, length);
        } else {
            byte[] data = new byte[length];
            payload.getBytes(payload.readerIndex(), data);
            first = length > 0 ? data[0] & 0xFF : 0;
            violation = PacketScanner.scan(data);
        }
        String type = PacketScanner.typeName(first);
        if (violation == null) {
            INBOUND_TYPE.set(type);
            return true;
        }
        payload.release();
        if (event.getHandler() instanceof NetHandlerPlayServer) {
            NetHandlerPlayServer handler = (NetHandlerPlayServer) event.getHandler();
            warn(handler.player, type, violation.code.name(), "预检没过：" + violation + "，已断开连接", null, null);
            handler.netManager.disableAutoRead();
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server != null) {
                server.addScheduledTask(() -> handler.disconnect(new TextComponentString(DISCONNECT_REASON)));
            }
        }
        return false;
    }

    /**
     * IC2 把解码好的包交给主线程时：服务端的包裹一层，记下是谁发的，后面各项检查据此知道发包的玩家。
     * 客户端一侧的任务原样返回。
     */
    public static Runnable wrap(Runnable task, boolean simulating, @Nullable EntityPlayer player) {
        if (!simulating || !(player instanceof EntityPlayerMP)) {
            return task;
        }
        String type = INBOUND_TYPE.get();
        return new SenderTask((EntityPlayerMP) player, type == null ? "?" : type, task);
    }

    private static final class SenderTask implements Runnable {
        final EntityPlayerMP sender;
        final String packetType;
        private final Runnable task;

        SenderTask(EntityPlayerMP sender, String packetType, Runnable task) {
            this.sender = sender;
            this.packetType = packetType;
            this.task = task;
        }

        @Override
        public void run() {
            SenderTask outer = CURRENT.get();
            CURRENT.set(this);
            try {
                task.run();
            } finally {
                if (outer == null) {
                    CURRENT.remove();
                } else {
                    CURRENT.set(outer);
                }
            }
        }
    }

    // ---- 主线程上的各项检查 ----

    /** 包里“维度 + 坐标”指到的方块实体：服务端的世界里区块没加载就当没有 */
    @Nullable
    public static TileEntity resolveTile(World world, BlockPos pos) {
        if (!world.isRemote && !world.isBlockLoaded(pos)) {
            SenderTask current = CURRENT.get();
            warn(current == null ? null : current.sender, current == null ? "?" : current.packetType, "UNLOADED", "目标区块没加载", world, pos);
            return null;
        }
        return world.getTileEntity(pos);
    }

    /** 界面按钮事件：能不能交给这台机器 */
    public static boolean allowTileEvent(Object listener, @Nullable EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP) || !(listener instanceof TileEntity)) {
            return true;
        }
        TileEntity te = (TileEntity) listener;
        String denied = machineAccess((EntityPlayerMP) player, te);
        if (denied != null) {
            warn((EntityPlayerMP) player, "TileEntityEvent", denied, denied, te.getWorld(), te.getPos());
            return false;
        }
        return true;
    }

    /** 要求打开界面：能不能给这个玩家打开 */
    public static boolean allowOpenGui(@Nullable EntityPlayer player, @Nullable IHasGui gui) {
        if (!(player instanceof EntityPlayerMP) || gui == null) {
            return true;
        }
        EntityPlayerMP sender = (EntityPlayerMP) player;
        TileEntity te = gui instanceof TileEntity ? (TileEntity) gui : null;
        String denied = te == null ? aliveAndPresent(sender) : useAccess(sender, te);
        if (denied != null) {
            warn(sender, "RequestGUI", denied, denied, te == null ? null : te.getWorld(), te == null ? null : te.getPos());
            return false;
        }
        return true;
    }

    /**
     * 改字段：能不能把 {@code value} 写进 {@code target}（机器、界面或手持物品界面）的 {@code fieldName}。
     * 不是服务端替客户端包做的（没有发包的玩家）就放行。
     */
    public static boolean allowFieldWrite(@Nullable Object target, String fieldName, @Nullable Object value) {
        SenderTask current = CURRENT.get();
        if (current == null || target == null) {
            return true;
        }
        EntityPlayerMP sender = current.sender;
        TileEntity te = target instanceof TileEntity ? (TileEntity) target : null;
        String denied = te == null ? null : machineAccess(sender, te);
        if (denied == null) {
            Field field = findField(target.getClass(), fieldName);
            if (field == null) {
                // 没有这个字段：IC2 自己会记一条并且不写
                return true;
            }
            try {
                field.setAccessible(true);
                denied = FieldValueRules.check(field, field.get(target), value);
            } catch (ReflectiveOperationException | RuntimeException e) {
                denied = "读不到字段现在的值";
            }
            if (denied != null) {
                denied = "字段 " + fieldName + "：" + denied;
            }
        }
        if (denied != null) {
            warn(sender, current.packetType, denied, denied, te == null ? null : te.getWorld(), te == null ? null : te.getPos());
            return false;
        }
        return true;
    }

    /** 物品附带数据（伪装器记下扫到的方块）：形状不对的不交给物品 */
    public static boolean allowItemData(Object listener, @Nullable EntityPlayer player, @Nullable Object[] data) {
        if (!(player instanceof EntityPlayerMP) || CURRENT.get() == null || !(listener instanceof ItemObscurator)) {
            return true;
        }
        // 伪装器：方块、方块状态的写法、朝向序号、各面的颜色
        boolean ok = data != null && data.length >= 4 && data[0] instanceof Block && data[1] instanceof String
                && data[2] instanceof Integer && (Integer) data[2] >= 0 && (Integer) data[2] < 6 && data[3] instanceof int[];
        if (!ok) {
            warn((EntityPlayerMP) player, "PlayerItemData", "SHAPE", "附带数据的形状不对", null, null);
        }
        return ok;
    }

    /** 物品事件：玩家手里得拿着这种物品 */
    public static boolean allowItemEvent(@Nullable ItemStack stack, @Nullable EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP) || stack == null) {
            return true;
        }
        if (stack.isEmpty() || (player.getHeldItemMainhand().getItem() != stack.getItem() && player.getHeldItemOffhand().getItem() != stack.getItem())) {
            warn((EntityPlayerMP) player, "ItemEvent", "NOT_HELD", "手里没有这种物品", null, null);
            return false;
        }
        return true;
    }

    // ---- 规则 ----

    /**
     * 玩家能不能经由包去动这台机器（按按钮、改字段）。IC2 自己的机器：这些包都只从这台机器的界面里发出，
     * 所以要求玩家正开着它的界面。别的模组借 IC2 通道的方块实体不一定用 IC2 的界面，按“像右键这个方块一样”查。
     */
    @Nullable
    private static String machineAccess(EntityPlayerMP player, TileEntity te) {
        if (te.isInvalid() || te.getWorld() != player.world) {
            return "方块实体已失效或不在同一个世界";
        }
        if (hasGuiOpen(player, te)) {
            return null;
        }
        if (te.getClass().getName().startsWith("ic2.")) {
            return "没开着这台机器的界面";
        }
        return useAccess(player, te);
    }

    /** 玩家开着的是不是这台机器的 IC2 界面 */
    static boolean hasGuiOpen(EntityPlayerMP player, TileEntity te) {
        return player.openContainer instanceof ContainerBase && ((ContainerBase<?>) player.openContainer).base == te;
    }

    /** 像右键这个方块一样：活着、不是旁观、同一个世界、8 格内、个人方块有权限、出生点保护与保护插件都许 */
    @Nullable
    private static String useAccess(EntityPlayerMP player, TileEntity te) {
        String denied = aliveAndPresent(player);
        if (denied != null) {
            return denied;
        }
        World world = te.getWorld();
        BlockPos pos = te.getPos();
        if (te.isInvalid() || world != player.world) {
            return "方块实体已失效或不在同一个世界";
        }
        if (!GuardRules.withinReach(player.posX, player.posY, player.posZ, pos.getX(), pos.getY(), pos.getZ())) {
            return "离得太远";
        }
        if (te instanceof IPersonalBlock && !((IPersonalBlock) te).permitsAccess(player.getGameProfile())) {
            return "不是主人";
        }
        if (!world.isBlockModifiable(player, pos)) {
            return "出生点保护";
        }
        if (world instanceof WorldServer && !ProtectionQueries.canInteract(player, (WorldServer) world, pos)) {
            return "保护插件不许";
        }
        return null;
    }

    @Nullable
    private static String aliveAndPresent(EntityPlayerMP player) {
        return !player.isEntityAlive() || player.isSpectator() ? "玩家已死亡或在旁观" : null;
    }

    /** 同 IC2 找字段的办法：从这个类往父类找 */
    @Nullable
    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                // 接着看父类
            }
        }
        return null;
    }

    /** 记一条日志；同一个玩家、同一种原因（{@code reasonKey}）10 秒内只记一条 */
    private static void warn(@Nullable EntityPlayerMP player, String packetType, String reasonKey, String reason, @Nullable World world,
                             @Nullable BlockPos pos) {
        String name = player == null ? "?" : player.getName();
        if (!WARNINGS.tryAcquire(name, reasonKey)) {
            return;
        }
        String where = world == null || pos == null ? "-"
                : "维度 " + world.provider.getDimension() + " (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
        LOG.warn("IC2 守卫：没照办 {} 发来的 {}（{}），位置 {}", name, packetType, reason, where);
    }
}
