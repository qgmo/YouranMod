package moe.qingu.youran.litho;

import moe.qingu.youran.YouranMod;
import moe.qingu.youran.logic.litho.LithoStructure;
import moe.qingu.youran.logic.litho.LithoStructure.Part;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 主方块失效时的善后（服主 12-10）。主方块（对准台那格）的方块实体会被别人删掉：比如 SpongeForge 的方块实体激活
 * 按 0 的 tick 间隔取模、抛异常，开着 Forge 的 {@code removeErroringTileEntities} 时这个方块实体被移除，世界再现建一个空的
 * （没成形、不知道朝向）。这时别的 77 格还成形着、指着它：右键没反应，锤子敲不成形，挖掉对准台也只掉它自己。
 *
 * <p>这里按那些格自己记的朝向 / 镜像找出同一台，放回原来的方块（光源清掉接入），玩家再用锤子敲对准台就能重新成形。
 * 原来主方块里的东西随方块实体一起没了，找不回来。正常的整台拆开（{@link TileLithoMaster#disassemble}）也用这里放回方块。
 */
public final class LithoRecovery {
    private LithoRecovery() {
    }

    /** 这个位置的主方块是好的：方块实体是主方块且成形 */
    public static boolean masterValid(World world, BlockPos masterPos) {
        if (!world.isBlockLoaded(masterPos)) {
            return false;
        }
        TileEntity te = world.getTileEntity(masterPos);
        return te instanceof TileLithoMaster && ((TileLithoMaster) te).formed;
    }

    /**
     * 主方块失效时，把指着 {@code masterPos} 的那一台放回原来的方块；{@code skip}（正在被挖掉的那格）不动。
     * 主方块是好的、或所在区块没加载时什么都不做。返回放回了几格。
     */
    public static int revertOrphans(World world, BlockPos masterPos, @Nullable BlockPos skip) {
        // 主方块所在区块没加载时判断不了，不动
        if (world.isRemote || !world.isBlockLoaded(masterPos) || masterValid(world, masterPos)) {
            return 0;
        }
        EnumFacing bestFacing = null;
        boolean bestMirrored = false;
        int best = 0;
        for (EnumFacing facing : EnumFacing.HORIZONTALS) {
            for (boolean mirrored : new boolean[]{false, true}) {
                int n = attached(world, masterPos, facing, mirrored);
                if (n > best) {
                    best = n;
                    bestFacing = facing;
                    bestMirrored = mirrored;
                }
            }
        }
        if (bestFacing != null) {
            YouranMod.LOG.warn("光刻机主方块 {} 失效，把还指着它的 {} 格放回原方块", masterPos, best);
            return revert(world, masterPos, bestFacing, bestMirrored, skip);
        }
        // 没有别的格指着它了：只剩主方块那格的空壳
        IBlockState s = world.getBlockState(masterPos);
        if (!masterPos.equals(skip) && s.getBlock() instanceof BlockLithoPart && BlockLithoPart.part(s) == Part.ALIGNER) {
            IBlockState original = LithoParts.original(Part.ALIGNER);
            if (original != null) {
                world.setBlockState(masterPos, original, 3);
                return 1;
            }
        }
        return 0;
    }

    /** 按这个朝向 / 镜像，有几格成形着、指着 {@code masterPos}、格编号也对得上 */
    static int attached(World world, BlockPos masterPos, EnumFacing facing, boolean mirrored) {
        int n = 0;
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    if (LithoParts.partAt(h, l, w) == null) {
                        continue;
                    }
                    BlockPos p = LithoFormation.posOf(masterPos, facing, mirrored, h, l, w);
                    if (p.equals(masterPos) || !world.isBlockLoaded(p)) {
                        continue;
                    }
                    TileEntity te = world.getTileEntity(p);
                    if (te instanceof TileLithoPart) {
                        TileLithoPart t = (TileLithoPart) te;
                        if (t.formed && t.index == LithoStructure.index(h, l, w) && t.facing == facing && t.mirrored == mirrored
                                && t.masterPos().equals(masterPos)) {
                            n++;
                        }
                    }
                }
            }
        }
        return n;
    }

    /**
     * 按朝向 / 镜像把这一台的格子放回原来的方块：方块是光刻机、种类对得上，且方块实体成形着指着 {@code masterPos}，
     * 或者是没成形的空壳。指着别的主方块的格不动；{@code skip} 不动；光源清掉接入。返回放回了几格。
     */
    static int revert(World world, BlockPos masterPos, EnumFacing facing, boolean mirrored, @Nullable BlockPos skip) {
        boolean was = TileLithoMaster.disassembling;
        TileLithoMaster.disassembling = true;
        try {
            List<BlockPos> cells = new ArrayList<>();
            List<IBlockState> originals = new ArrayList<>();
            for (int h = 0; h < LithoStructure.HEIGHT; h++) {
                for (int l = 0; l < LithoStructure.LENGTH; l++) {
                    for (int w = 0; w < LithoStructure.WIDTH; w++) {
                        Part part = LithoParts.partAt(h, l, w);
                        if (part == null) {
                            continue;
                        }
                        BlockPos p = LithoFormation.posOf(masterPos, facing, mirrored, h, l, w);
                        if (!world.isBlockLoaded(p)) {
                            continue;
                        }
                        IBlockState s = world.getBlockState(p);
                        if (!(s.getBlock() instanceof BlockLithoPart) || BlockLithoPart.part(s) != part) {
                            continue;
                        }
                        TileEntity te = world.getTileEntity(p);
                        if (te instanceof TileLithoPart) {
                            TileLithoPart t = (TileLithoPart) te;
                            if (t.formed && !t.masterPos().equals(masterPos)) {
                                continue;
                            }
                            t.formed = false;
                        }
                        cells.add(p);
                        originals.add(LithoParts.original(part));
                    }
                }
            }
            TileLightSource light = BlockLightSource.at(world, masterPos.up());
            if (light != null && masterPos.equals(light.master())) {
                light.link(null);
            }
            int n = 0;
            for (int i = 0; i < cells.size(); i++) {
                BlockPos p = cells.get(i);
                IBlockState s = originals.get(i);
                if (p.equals(skip) || s == null) {
                    continue;
                }
                world.setBlockState(p, s, 3);
                n++;
            }
            return n;
        } finally {
            TileLithoMaster.disassembling = was;
        }
    }

    /**
     * 结构核对（服主 12-10：有搬方块的手段不经过正常挖掘）：每一格还是这一台的、方块实体指着主方块，光源还接在这里。
     * 有不对的返回说明；都对，或有的格所在区块没加载（这回判断不了）时返回 null。
     */
    @Nullable
    static String structureProblem(World world, BlockPos masterPos, EnumFacing facing, boolean mirrored) {
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    char c = LithoStructure.at(h, l, w);
                    if (c == LithoStructure.EMPTY) {
                        continue;
                    }
                    BlockPos p = LithoFormation.posOf(masterPos, facing, mirrored, h, l, w);
                    if (!world.isBlockLoaded(p)) {
                        return null;
                    }
                    if (c == LithoStructure.LIGHT_SOURCE) {
                        TileLightSource light = BlockLightSource.at(world, p);
                        if (light == null || !masterPos.equals(light.master())) {
                            return "光源 " + p;
                        }
                        continue;
                    }
                    IBlockState s = world.getBlockState(p);
                    if (!(s.getBlock() instanceof BlockLithoPart) || BlockLithoPart.part(s) != LithoParts.partAt(h, l, w)) {
                        return "方块 " + p + " 是 " + s;
                    }
                    TileEntity te = world.getTileEntity(p);
                    if (!(te instanceof TileLithoPart)) {
                        return "方块实体 " + p;
                    }
                    TileLithoPart t = (TileLithoPart) te;
                    if (!t.formed || t.index != LithoStructure.index(h, l, w) || t.facing != facing || t.mirrored != mirrored
                            || !t.masterPos().equals(masterPos)) {
                        return "格子 " + p + " 不指着这里";
                    }
                }
            }
        }
        return null;
    }
}
