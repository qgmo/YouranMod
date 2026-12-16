package moe.qingu.youran.compat.ic2.guard;

import com.flowpowered.math.vector.Vector3d;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.spongepowered.api.Sponge;
import org.spongepowered.api.block.BlockSnapshot;
import org.spongepowered.api.data.type.HandTypes;
import org.spongepowered.api.entity.living.player.Player;
import org.spongepowered.api.event.CauseStackManager;
import org.spongepowered.api.event.SpongeEventFactory;
import org.spongepowered.api.event.block.InteractBlockEvent;
import org.spongepowered.api.event.cause.EventContextKeys;
import org.spongepowered.api.util.Direction;
import org.spongepowered.api.util.Tristate;
import org.spongepowered.api.world.Location;
import org.spongepowered.api.world.World;

import java.util.Optional;

/**
 * 有 SpongeForge 时替 IC2 问保护插件（只由 {@link ProtectionQueries} 调用；没有 Sponge 时这个类不会被加载）。
 * IC2 经由包打开界面不经过 Sponge 平时拿来问保护插件的事件，所以照 Sponge 自己在玩家主手右键方块时发的事件
 * （{@link InteractBlockEvent.Secondary.MainHand}）发一次，只问、不动世界。事件被取消，或“使用方块”被定为不许，就是“不许”。
 * 只在服务端主线程调用。
 */
final class SpongeQueries {
    private SpongeQueries() {
    }

    static boolean canInteract(WorldServer world, BlockPos pos, EntityPlayerMP entity) {
        Player player = (Player) (Object) entity;
        Location<World> location = location(world, pos);
        BlockSnapshot target = location.createSnapshot();
        try (CauseStackManager.StackFrame frame = Sponge.getCauseStackManager().pushCauseFrame()) {
            frame.pushCause(player);
            frame.addContext(EventContextKeys.OWNER, player);
            frame.addContext(EventContextKeys.NOTIFIER, player);
            frame.addContext(EventContextKeys.USED_HAND, HandTypes.MAIN_HAND);
            InteractBlockEvent.Secondary.MainHand event = SpongeEventFactory.createInteractBlockEventSecondaryMainHand(
                    frame.getCurrentCause(), Tristate.UNDEFINED, Tristate.UNDEFINED, Tristate.UNDEFINED, Tristate.UNDEFINED,
                    HandTypes.MAIN_HAND, Optional.of(new Vector3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5)),
                    target, Direction.UP);
            if (Sponge.getEventManager().post(event)) {
                return false;
            }
            return event.getUseBlockResult() != Tristate.FALSE;
        }
    }

    private static Location<World> location(WorldServer world, BlockPos pos) {
        return new Location<>((World) (Object) world, pos.getX(), pos.getY(), pos.getZ());
    }
}
