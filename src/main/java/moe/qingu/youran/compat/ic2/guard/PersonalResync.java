package moe.qingu.youran.compat.ic2.guard;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * IC2 有主人的方块实体（个人保险箱、交易机、能量交易机）经物品栏接口（{@link PersonalItemHandler}）对外开放的格子一变，这一 tick 结束时
 * 把附近开着界面的玩家的界面整个重发一次。
 *
 * <p>为什么要重发：客户端点格子时先自己按本地那份方块实体预判结果，服务端算完后只比较“被点的格子点之前是什么”，两边一样就不纠正。
 * 别的模组的界面（如匠魂合成站的侧栏）接着交易机时，付款格收不收东西要看“要价”，而要价属于主人、接口里读出来是空的，
 * 客户端那份也就是空的，于是客户端判断付款格不收、服务端却照常收下成交，客户端手上多显示一个付款物，直到关掉界面。
 * 旧客户端（没有本模组客户端改动的）同样靠本地判断。重发一次（所有格子加手上拿着的）客户端就和服务端一致了。
 *
 * <p>重发给谁：同一个世界里、开着界面（不是自己的背包）、离这个方块 {@value #RANGE} 格以内的玩家。别的模组接这个接口时可能把格子
 * 包一层（匠魂合成站的侧栏就是），从界面的格子认不出接的是谁，所以按距离找（这些界面都要求玩家站在旁边）；
 * 多发给旁边开着别的界面的玩家一次也只是把他那边已有的东西再发一遍。只在开放的格子真被放进、取出、改写时才重发。
 */
public final class PersonalResync {
    /** 离方块多远以内的玩家（格）：原版和 IC2 的界面都要求 8 格以内，合成站之类还隔着一格，留宽一点 */
    static final int RANGE = 16;

    private static final Set<TileEntity> CHANGED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean registered;

    private PersonalResync() {
    }

    /** 挂到 Forge 的事件总线上（装了 IC2 时调一次） */
    public static synchronized void register() {
        if (!registered) {
            registered = true;
            MinecraftForge.EVENT_BUS.register(new PersonalResync());
        }
    }

    /** 交给方块实体 {@code tile} 的 {@link PersonalItemHandler} 的监听 */
    public static PersonalItemHandler.Listener listenerFor(TileEntity tile) {
        return handler -> changed(tile);
    }

    /** 只记服务端主线程上的变化（客户端那份方块实体的变化不管） */
    private static void changed(TileEntity tile) {
        World world = tile.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null && server.isCallingFromMinecraftThread()) {
            CHANGED.add(tile);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || CHANGED.isEmpty()) {
            return;
        }
        List<EntityPlayerMP> resend = new ArrayList<>();
        for (TileEntity tile : CHANGED) {
            World world = tile.getWorld();
            if (world == null || tile.isInvalid()) {
                continue;
            }
            BlockPos pos = tile.getPos();
            for (EntityPlayer player : world.playerEntities) {
                if (player instanceof EntityPlayerMP && !resend.contains(player)
                        && resends(player.openContainer == null || player.openContainer == player.inventoryContainer,
                        player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5))) {
                    resend.add((EntityPlayerMP) player);
                }
            }
        }
        CHANGED.clear();
        for (EntityPlayerMP player : resend) {
            Container open = player.openContainer;
            player.sendContainerToPlayer(open);
        }
    }

    /** 要不要把这个玩家开着的界面重发：开着别的界面（不是自己的背包）、离方块 {@link #RANGE} 格以内 */
    static boolean resends(boolean onlyOwnInventory, double distanceSq) {
        return !onlyOwnInventory && distanceSq <= (double) RANGE * RANGE;
    }
}
