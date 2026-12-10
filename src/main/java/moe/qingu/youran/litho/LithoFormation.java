package moe.qingu.youran.litho;

import moe.qingu.youran.logic.litho.LithoStructure;
import moe.qingu.youran.logic.litho.LithoStructure.Part;
import moe.qingu.youran.registry.ModBlocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.function.BooleanSupplier;

/**
 * 光刻机的结构检查与成形（锤子敲对准台时由多方块接口调用）。照沉浸工程：朝向取被敲的那一面（敲顶面、底面时取玩家朝向），
 * 正常、镜像各查一次；通过后除光源外每一格换成 {@link BlockLithoPart}，光源原样保留、记下主方块。
 * 门洞、小间这些空格要空着（{@link #mustBeClear}），别的都对、只是空格被占了时告诉玩家是哪一格。
 * 不引用沉浸工程的类（沉浸工程的方块按注册名认，见 {@link LithoParts}）。
 */
public final class LithoFormation {
    private LithoFormation() {
    }

    /** 用锤子成形（沉浸工程的多方块接口，带它的 Post 事件）；装了沉浸工程时由 {@code LithoMultiblock} 设，修复失效的主方块时用 */
    public interface Former {
        boolean form(World world, BlockPos clicked, EnumFacing side, EntityPlayer player);
    }

    @Nullable
    public static Former hammerFormer;

    /** 结构检查的结果：对得上、对不上，或别的都对、只是有一格该空着的被占了（{@link Check#blocked}） */
    static final class Check {
        static final Check OK = new Check(true, null);
        static final Check MISMATCH = new Check(false, null);

        final boolean ok;
        @Nullable
        final BlockPos blocked;

        Check(boolean ok, @Nullable BlockPos blocked) {
            this.ok = ok;
            this.blocked = blocked;
        }
    }

    /** 敲在对准台 {@code clicked} 的 {@code side} 面上；{@code post} 在检查通过、替换之前调用（沉浸工程的 Post 事件，返回 false 表示被取消） */
    public static boolean tryForm(World world, BlockPos clicked, EnumFacing side, EntityPlayer player, BooleanSupplier post) {
        if (world.getBlockState(clicked).getBlock() != ModBlocks.alignmentTable) {
            return false;
        }
        // 主方块失效后对准台被挖掉又放回：还成形着、指着这里的格先放回原方块，再照常检查（服主 12-10）
        LithoRecovery.revertOrphans(world, clicked, null);
        // 正面朝着玩家：敲的是正面，往背面的方向就是被敲那一面的反方向
        EnumFacing facing = side.getAxis() == EnumFacing.Axis.Y ? player.getHorizontalFacing() : side.getOpposite();
        boolean mirrored = false;
        Check normal = check(world, clicked, facing, false);
        if (!normal.ok) {
            Check flipped = check(world, clicked, facing, true);
            if (!flipped.ok) {
                BlockPos blocked = normal.blocked != null ? normal.blocked : flipped.blocked;
                if (blocked != null && !world.isRemote) {
                    player.sendMessage(new TextComponentTranslation("youranmod.litho.form.blocked", blocked.getX(), blocked.getY(), blocked.getZ()));
                }
                return false;
            }
            mirrored = true;
        }
        if (!post.getAsBoolean()) {
            return false;
        }
        form(world, clicked, facing, mirrored);
        return true;
    }

    /**
     * 该空着的格（服主 12-10）：机身里（第 0–2 层）的空格，也就是门洞和小间。放了方块会挡在对准台前面（右键点到的是它）、
     * 和整机模型叠在一起。顶层的空格在屋顶上面、不挨着整机，不管。
     */
    static boolean mustBeClear(int h, int l, int w) {
        return h < LithoStructure.HEIGHT - 1 && LithoStructure.at(h, l, w) == LithoStructure.EMPTY;
    }

    /** 该空着的格认空气和能直接替换的方块（草、雪片、藤蔓、液体之类，成形时清掉） */
    static boolean clear(World world, BlockPos p) {
        IBlockState s = world.getBlockState(p);
        return s.getBlock().isAir(s, world, p) || s.getBlock().isReplaceable(world, p);
    }

    static BlockPos posOf(BlockPos master, EnumFacing facing, boolean mirrored, int h, int l, int w) {
        return master.offset(facing, l - LithoStructure.MASTER_L).offset(TileLithoPart.wDir(facing, mirrored), w - LithoStructure.MASTER_W)
                .up(h - LithoStructure.MASTER_H);
    }

    static Check check(World world, BlockPos master, EnumFacing facing, boolean mirrored) {
        BlockPos blocked = null;
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    char c = LithoStructure.at(h, l, w);
                    if (c == LithoStructure.EMPTY) {
                        if (mustBeClear(h, l, w)) {
                            BlockPos p = posOf(master, facing, mirrored, h, l, w);
                            if (!world.isBlockLoaded(p)) {
                                return Check.MISMATCH;
                            }
                            if (blocked == null && !clear(world, p)) {
                                blocked = p;
                            }
                        }
                        continue;
                    }
                    BlockPos p = posOf(master, facing, mirrored, h, l, w);
                    if (!world.isBlockLoaded(p)) {
                        return Check.MISMATCH;
                    }
                    IBlockState state = world.getBlockState(p);
                    if (c == LithoStructure.LIGHT_SOURCE) {
                        if (!LithoParts.isLightSource(state)) {
                            return Check.MISMATCH;
                        }
                        TileLightSource light = BlockLightSource.at(world, p);
                        if (light == null || (light.master() != null && !light.master().equals(master))) {
                            return Check.MISMATCH;
                        }
                        continue;
                    }
                    Part part = LithoStructure.Part.bySymbol(c);
                    if (part == null || !LithoParts.matches(part, state)) {
                        return Check.MISMATCH;
                    }
                }
            }
        }
        return blocked == null ? Check.OK : new Check(false, blocked);
    }

    static void form(World world, BlockPos master, EnumFacing facing, boolean mirrored) {
        BlockLithoPart block = (BlockLithoPart) ModBlocks.lithoPart;
        // 该空着的格里能替换的方块（草、雪片等）清掉，免得挡在对准台前面
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    if (mustBeClear(h, l, w)) {
                        BlockPos p = posOf(master, facing, mirrored, h, l, w);
                        if (!world.isAirBlock(p)) {
                            world.setBlockToAir(p);
                        }
                    }
                }
            }
        }
        // 先放主方块（其他格要找它）；漏斗、投掷器被替换时自己会把里面的东西掉出来（原版 breakBlock）
        for (int pass = 0; pass < 2; pass++) {
            for (int h = 0; h < LithoStructure.HEIGHT; h++) {
                for (int l = 0; l < LithoStructure.LENGTH; l++) {
                    for (int w = 0; w < LithoStructure.WIDTH; w++) {
                        Part part = LithoParts.partAt(h, l, w);
                        if (part == null || (part == Part.ALIGNER) != (pass == 0)) {
                            continue;
                        }
                        BlockPos p = posOf(master, facing, mirrored, h, l, w);
                        world.setBlockState(p, block.stateFor(part), 2);
                        TileEntity te = world.getTileEntity(p);
                        if (te instanceof TileLithoPart) {
                            ((TileLithoPart) te).setup(LithoStructure.index(h, l, w), master, facing, mirrored);
                        }
                    }
                }
            }
        }
        TileEntity m = world.getTileEntity(master);
        if (m instanceof TileLithoMaster) {
            ((TileLithoMaster) m).onFormed();
        }
        // 方块实体的数据（朝向、格子）设好后再通知客户端
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    if (LithoStructure.at(h, l, w) != LithoStructure.EMPTY) {
                        BlockPos p = posOf(master, facing, mirrored, h, l, w);
                        IBlockState s = world.getBlockState(p);
                        world.notifyBlockUpdate(p, s, s, 3);
                        world.notifyNeighborsOfStateChange(p, s.getBlock(), true);
                    }
                }
            }
        }
    }
}
