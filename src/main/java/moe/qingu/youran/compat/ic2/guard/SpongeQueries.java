package moe.qingu.youran.compat.ic2.guard;

import com.flowpowered.math.vector.Vector3d;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import org.spongepowered.api.Sponge;
import org.spongepowered.api.block.BlockSnapshot;
import org.spongepowered.api.data.type.HandTypes;
import org.spongepowered.api.entity.Entity;
import org.spongepowered.api.entity.living.Living;
import org.spongepowered.api.entity.living.player.Player;
import org.spongepowered.api.event.CauseStackManager;
import org.spongepowered.api.event.SpongeEventFactory;
import org.spongepowered.api.event.block.ChangeBlockEvent;
import org.spongepowered.api.event.block.InteractBlockEvent;
import org.spongepowered.api.event.cause.EventContextKeys;
import org.spongepowered.api.event.cause.entity.spawn.SpawnTypes;
import org.spongepowered.api.event.world.ExplosionEvent;
import org.spongepowered.api.item.inventory.ItemStack;
import org.spongepowered.api.item.inventory.ItemStackSnapshot;
import org.spongepowered.api.util.Direction;
import org.spongepowered.api.util.Tristate;
import org.spongepowered.api.world.Location;
import org.spongepowered.api.world.World;
import org.spongepowered.api.world.explosion.Explosion;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 有 SpongeForge 时替 IC2 问保护插件（只由 {@link ProtectionQueries} 调用；没有 Sponge 时这个类不会被加载）。
 * IC2 的这几样事不经过 Sponge 平时拿来问保护插件的事件，所以照 Sponge 自己在同样场合发的事件各发一次，只问、不动世界：
 * <ul>
 *     <li>打开界面：玩家主手右键方块（{@link InteractBlockEvent.Secondary.MainHand}）；</li>
 *     <li>镭射打方块：玩家要破坏这一格（{@link ChangeBlockEvent.Pre}，上下文照玩家挖方块时的写）；</li>
 *     <li>爆炸：爆炸前（{@link ExplosionEvent.Pre}）与爆炸要波及这些位置（{@link ExplosionEvent.Detonate}）；</li>
 *     <li>机器改方块：这一格的方块逻辑要动了（{@link ChangeBlockEvent.Pre}），起因是机器，放机器的人在线时跟在后面。</li>
 * </ul>
 * 事件被取消，或者爆炸波及的位置被插件删掉了哪怕一个，就是“不许”。只在服务端主线程调用。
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

    /** 玩家（经由 {@code shot}，如镭射束）要破坏这一格 */
    static boolean canBreak(WorldServer world, BlockPos pos, EntityPlayerMP entity, @Nullable net.minecraft.entity.Entity shot) {
        Player player = (Player) (Object) entity;
        try (CauseStackManager.StackFrame frame = Sponge.getCauseStackManager().pushCauseFrame()) {
            if (shot != null) {
                frame.pushCause(shot);
            }
            frame.pushCause(player);
            frame.addContext(EventContextKeys.OWNER, player);
            frame.addContext(EventContextKeys.NOTIFIER, player);
            frame.addContext(EventContextKeys.PLAYER_BREAK, (World) (Object) world);
            frame.addContext(EventContextKeys.SPAWN_TYPE, SpawnTypes.DROPPED_ITEM);
            frame.addContext(EventContextKeys.USED_ITEM, player.getItemInHand(HandTypes.MAIN_HAND)
                    .map(ItemStack::createSnapshot).orElse(ItemStackSnapshot.NONE));
            ChangeBlockEvent.Pre event = SpongeEventFactory.createChangeBlockEventPre(frame.getCurrentCause(),
                    Collections.singletonList(location(world, pos)));
            return !Sponge.getEventManager().post(event);
        }
    }

    /**
     * 一次爆炸要波及 {@code positions} 这些方块。
     *
     * @param source  爆炸物（炸药、点着的工业 TNT、镭射束），没有时为 null（机器、反应堆）
     * @param igniter 引爆的生物，不知道时为 null
     */
    static boolean explosionAllowed(WorldServer world, Vec3d center, float radius, @Nullable net.minecraft.entity.Entity source,
                                    @Nullable EntityLivingBase igniter, List<BlockPos> positions) {
        World spongeWorld = (World) (Object) world;
        try (CauseStackManager.StackFrame frame = Sponge.getCauseStackManager().pushCauseFrame()) {
            // 起因从远到近：世界、爆炸物、引爆者（最后放进去的排在最前）
            frame.pushCause(spongeWorld);
            if (source != null) {
                frame.pushCause(source);
            }
            if (igniter != null) {
                frame.pushCause(igniter);
                frame.addContext(EventContextKeys.IGNITER, (Living) (Object) igniter);
                if (igniter instanceof EntityPlayerMP) {
                    frame.addContext(EventContextKeys.OWNER, (Player) (Object) igniter);
                    frame.addContext(EventContextKeys.NOTIFIER, (Player) (Object) igniter);
                }
            }
            Explosion explosion = Explosion.builder()
                    .location(new Location<>(spongeWorld, center.x, center.y, center.z))
                    .radius(radius)
                    .shouldBreakBlocks(true)
                    .shouldDamageEntities(true)
                    .canCauseFire(false)
                    .shouldPlaySmoke(false)
                    .build();
            ExplosionEvent.Pre pre = SpongeEventFactory.createExplosionEventPre(frame.getCurrentCause(), explosion, spongeWorld);
            if (Sponge.getEventManager().post(pre)) {
                return false;
            }
            List<Location<World>> affected = new ArrayList<>(positions.size());
            for (BlockPos pos : positions) {
                affected.add(location(world, pos));
            }
            ExplosionEvent.Detonate detonate = SpongeEventFactory.createExplosionEventDetonate(frame.getCurrentCause(), affected,
                    new ArrayList<Entity>(), explosion, spongeWorld);
            if (Sponge.getEventManager().post(detonate)) {
                return false;
            }
            return detonate.getAffectedLocations().size() == positions.size();
        }
    }

    /** Sponge 记着的“这一格方块是谁放的” */
    @Nullable
    static UUID creator(WorldServer world, BlockPos pos) {
        return ((World) (Object) world).getCreator(pos.getX(), pos.getY(), pos.getZ()).orElse(null);
    }

    /**
     * 机器 {@code machine} 要改 {@code target} 这一格（拆、放、换）。照 Sponge 在“方块逻辑要动某一格之前”发的
     * {@link ChangeBlockEvent.Pre} 发一次：起因的根是机器（方块实体）；{@code actor}（放机器的人，在线时）跟在后面，
     * 上下文的主人、通知者也是他，保护插件按他在那里有没有权限判断。没有 {@code actor} 时不带玩家，上下文写“玩家破坏”
     * （Universe Guard 只在有主人或“玩家破坏”时才管这类事件），就是按没有玩家身份问。
     * 根不是玩家，SpongeForge 不会把它转成 Forge 的破坏事件，别的模组看不到这次“问”。
     */
    static boolean machineChange(WorldServer world, BlockPos target, net.minecraft.tileentity.TileEntity machine,
                                 @Nullable EntityPlayerMP actor) {
        World spongeWorld = (World) (Object) world;
        try (CauseStackManager.StackFrame frame = Sponge.getCauseStackManager().pushCauseFrame()) {
            // 最后放进去的排在最前：机器是根，玩家在它后面
            if (actor != null) {
                Player player = (Player) (Object) actor;
                frame.pushCause(player);
                frame.addContext(EventContextKeys.OWNER, player);
                frame.addContext(EventContextKeys.NOTIFIER, player);
            } else {
                frame.addContext(EventContextKeys.PLAYER_BREAK, spongeWorld);
            }
            frame.pushCause(machine);
            frame.addContext(EventContextKeys.SPAWN_TYPE, SpawnTypes.BLOCK_SPAWNING);
            ChangeBlockEvent.Pre event = SpongeEventFactory.createChangeBlockEventPre(frame.getCurrentCause(),
                    Collections.singletonList(location(world, target)));
            return !Sponge.getEventManager().post(event);
        }
    }

    private static Location<World> location(WorldServer world, BlockPos pos) {
        return new Location<>((World) (Object) world, pos.getX(), pos.getY(), pos.getZ());
    }
}
