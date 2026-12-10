package moe.qingu.youran.litho;

import com.mojang.authlib.GameProfile;
import moe.qingu.youran.logic.litho.LithoStructure;
import moe.qingu.youran.logic.litho.LithoStructure.Part;
import moe.qingu.youran.registry.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 主方块失效（服主 12-10，生产 -92 69 -29）：SpongeForge 的方块实体激活按 0 的 tick 间隔取模抛异常，开着 Forge 的
 * removeErroringTileEntities 时主方块的方块实体被移除，世界现建一个空的。之后右键没反应、挖掉对准台只掉它自己、
 * 放回去锤子也敲不成形。在内存里的世界（{@link LithoTestWorld}）里搭一台、成形、删掉主方块的方块实体来复现。
 * 沉浸工程的方块用同名的假方块代替（按注册名、矿物词典认）。
 */
class LithoRecoveryTest {
    /** 有 16 个元数据的假方块（沉浸工程的金属板、装饰块等） */
    static final class MetaBlock extends Block {
        static final PropertyInteger META = PropertyInteger.create("meta", 0, 15);

        MetaBlock(String name) {
            super(Material.IRON);
            setRegistryName(new ResourceLocation(LithoParts.IE, name));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, META);
        }

        @SuppressWarnings("deprecation")
        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(META, meta);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(META);
        }

        @Override
        public int damageDropped(IBlockState state) {
            return state.getValue(META);
        }
    }

    /** 测试用的玩家：记下收到的提示 */
    static final class Tester extends EntityPlayer {
        final List<String> messages = new ArrayList<>();

        Tester(World world) {
            super(world, new GameProfile(new UUID(1, 2), "tester"));
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public void sendStatusMessage(ITextComponent text, boolean actionBar) {
            messages.add(((TextComponentTranslation) text).getKey());
        }

        @Override
        public void sendMessage(ITextComponent text) {
            messages.add(((TextComponentTranslation) text).getKey());
        }
    }

    static Item hammer;

    @BeforeAll
    static void boot() {
        Bootstrap.register();
        for (String name : new String[]{"sheetmetal", "metal_decoration0", "metal_decoration1", "stone_decoration", "metal_device1"}) {
            Block b = new MetaBlock(name);
            ForgeRegistries.BLOCKS.register(b);
            ItemBlock item = new ItemBlock(b);
            item.setHasSubtypes(true);
            item.setRegistryName(b.getRegistryName());
            ForgeRegistries.ITEMS.register(item);
        }
        OreDictionary.registerOre("blockSheetmetalSteel", LithoParts.item(Part.STEEL_SHEET));
        OreDictionary.registerOre("blockSheetmetalIron", LithoParts.item(Part.IRON_SHEET));
        OreDictionary.registerOre("scaffoldingSteel", LithoParts.item(Part.SCAFFOLDING));
        OreDictionary.registerOre("fenceSteel", LithoParts.item(Part.FENCE));
        ModBlocks.alignmentTable = new BlockAlignmentTable("alignment_table");
        ModBlocks.mercuryLightSource = new BlockLightSource("mercury_light_source");
        ModBlocks.lithoPart = new BlockLithoPart("lithography_machine");
        hammer = new Item() {
            @Override
            public Set<String> getToolClasses(ItemStack stack) {
                return Collections.singleton("IE_HAMMER");
            }
        };
    }

    LithoTestWorld world;
    Tester player;
    final BlockPos master = new BlockPos(100, 70, 200);
    final EnumFacing facing = EnumFacing.NORTH;

    @BeforeEach
    void setUp() {
        world = new LithoTestWorld();
        player = new Tester(world);
        LithoFormation.hammerFormer = (w, pos, side, p) -> LithoFormation.tryForm(w, pos, side, p, () -> true);
    }

    BlockPos cell(int h, int l, int w) {
        return LithoFormation.posOf(master, facing, false, h, l, w);
    }

    /** 按结构摆好原来的方块（光源格放汞灯光源） */
    void build() {
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    char c = LithoStructure.at(h, l, w);
                    if (c == LithoStructure.LIGHT_SOURCE) {
                        world.setBlockState(cell(h, l, w), ModBlocks.mercuryLightSource.getDefaultState(), 3);
                    } else if (c != LithoStructure.EMPTY) {
                        IBlockState s = LithoParts.original(LithoParts.partAt(h, l, w));
                        assertNotNull(s, String.valueOf(c));
                        world.setBlockState(cell(h, l, w), s, 3);
                    }
                }
            }
        }
    }

    /** 站在正面敲对准台的正面 */
    boolean hammerAligner() {
        return LithoFormation.tryForm(world, master, facing.getOpposite(), player, () -> true);
    }

    TileLithoMaster formedMaster() {
        TileEntity te = world.getTileEntity(master);
        assertTrue(te instanceof TileLithoMaster);
        assertTrue(((TileLithoMaster) te).formed());
        return (TileLithoMaster) te;
    }

    int lithoBlocks() {
        int n = 0;
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    if (world.getBlockState(cell(h, l, w)).getBlock() == ModBlocks.lithoPart) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /** 每一格都放回了原来的方块（光源原样留着、清了接入） */
    void assertOriginals() {
        for (int h = 0; h < LithoStructure.HEIGHT; h++) {
            for (int l = 0; l < LithoStructure.LENGTH; l++) {
                for (int w = 0; w < LithoStructure.WIDTH; w++) {
                    Part part = LithoParts.partAt(h, l, w);
                    if (part != null) {
                        assertTrue(LithoParts.matches(part, world.getBlockState(cell(h, l, w))), h + "," + l + "," + w);
                    }
                }
            }
        }
        TileLightSource light = BlockLightSource.at(world, master.up());
        assertNotNull(light);
        assertEquals(null, light.master());
    }

    /** 主方块的方块实体被删掉（Forge 的 removeErroringTileEntities），世界按方块现建一个空的 */
    TileEntity loseMaster() {
        world.removeTileEntity(master);
        TileEntity blank = world.getTileEntity(master);
        assertTrue(blank instanceof TileLithoMaster);
        assertFalse(((TileLithoMaster) blank).formed());
        return blank;
    }

    boolean rightClick(BlockPos pos, ItemStack held) {
        player.setHeldItem(EnumHand.MAIN_HAND, held);
        IBlockState s = world.getBlockState(pos);
        return s.getBlock().onBlockActivated(world, pos, s, player, EnumHand.MAIN_HAND, facing.getOpposite(), 0.5F, 0.5F, 0.5F);
    }

    @Test
    void formsWhenBuiltRight() {
        build();
        assertTrue(hammerAligner());
        formedMaster();
        assertEquals(LithoStructure.blockCount() - 1, lithoBlocks());
        assertEquals(master, BlockLightSource.at(world, master.up()).master());
    }

    /** 服主现场：主方块丢了 → 挖掉对准台 → 放回去 → 锤子敲 → 重新成形 */
    @Test
    void lostMasterMinedAndPutBackReforms() {
        build();
        assertTrue(hammerAligner());
        loseMaster();
        // 别的格还成形着、指着这里，右键对准台要有提示（原来什么都不做、返回 false）
        assertTrue(rightClick(master, ItemStack.EMPTY));
        assertEquals(Collections.singletonList("youranmod.litho.broken"), player.messages);
        // 挖掉对准台：同一台一起放回原方块，不留半台（原来 77 格还是成形的光刻机方块）
        world.setBlockToAir(master);
        assertEquals(0, lithoBlocks());
        // 放回对准台，锤子敲：照常成形
        world.setBlockState(master, ModBlocks.alignmentTable.getDefaultState(), 3);
        assertTrue(hammerAligner());
        formedMaster();
        assertEquals(LithoStructure.blockCount() - 1, lithoBlocks());
    }

    /** 不挖：锤子直接敲失效的对准台，放回原方块后接着成形 */
    @Test
    void hammerOnLostMasterReformsInPlace() {
        build();
        assertTrue(hammerAligner());
        loseMaster();
        assertTrue(rightClick(master, new ItemStack(hammer)));
        assertEquals(Collections.singletonList("youranmod.litho.reformed"), player.messages);
        formedMaster();
        assertEquals(LithoStructure.blockCount() - 1, lithoBlocks());
    }

    /** 锤子敲别的格：放回原方块，提示再敲对准台 */
    @Test
    void hammerOnOrphanPartReverts() {
        build();
        assertTrue(hammerAligner());
        loseMaster();
        BlockPos glass = cell(1, 0, 2);
        assertTrue(rightClick(glass, new ItemStack(hammer)));
        assertEquals(Collections.singletonList("youranmod.litho.recovered"), player.messages);
        assertOriginals();
        assertTrue(hammerAligner());
        formedMaster();
    }

    /** 挖掉失效机器的任意一格、敲掉光源，也一起放回 */
    @Test
    void breakingOrphanPartOrLightRevertsAll() {
        build();
        assertTrue(hammerAligner());
        loseMaster();
        world.setBlockToAir(cell(0, 3, 0));
        assertEquals(0, lithoBlocks());

        build();
        assertTrue(hammerAligner());
        loseMaster();
        world.setBlockToAir(master.up());
        assertEquals(0, lithoBlocks());
    }

    /** 正常的机器不受影响：右键黄玻璃不提示；挖掉一格整台拆开，主方块的东西掉出来 */
    @Test
    void healthyMachineStillDisassemblesAndDrops() {
        build();
        assertTrue(hammerAligner());
        TileLithoMaster m = formedMaster();
        m.inventory().insertItem(LithoSlots.GLOWSTONE, new ItemStack(Items.GLOWSTONE_DUST, 7), false);
        assertEquals(0, LithoRecovery.revertOrphans(world, master, null));
        world.setBlockToAir(cell(1, 0, 2));
        assertEquals(0, lithoBlocks());
        assertEquals(7, droppedCount(Items.GLOWSTONE_DUST));
    }

    /** 搬方块的手段不调 breakBlock（RFTools 建造者、带方块实体的活塞等）：主方块核对时发现，整台拆开、东西掉出来 */
    @Test
    void integrityCheckDisassemblesWhenPartMovedAway() {
        build();
        assertTrue(hammerAligner());
        TileLithoMaster m = formedMaster();
        m.inventory().insertItem(LithoSlots.GLOWSTONE, new ItemStack(Items.GLOWSTONE_DUST, 5), false);
        assertEquals(null, LithoRecovery.structureProblem(world, master, facing, false));
        assertFalse(m.checkIntegrity());
        // 先拿走方块实体再换方块（同搬运工具）：breakBlock 看不到方块实体，不会拆
        BlockPos moved = cell(2, 0, 0);
        world.removeTileEntity(moved);
        world.setBlockState(moved, Blocks.STONE.getDefaultState(), 3);
        assertSame(m, world.getTileEntity(master));
        assertTrue(m.checkIntegrity());
        assertFalse(m.formed());
        assertEquals(0, lithoBlocks());
        assertEquals(5, droppedCount(Items.GLOWSTONE_DUST));
    }

    /** 光源被搬走（同上，不经过 breakBlock） */
    @Test
    void integrityCheckNoticesLightMovedAway() {
        build();
        assertTrue(hammerAligner());
        TileLithoMaster m = formedMaster();
        world.removeTileEntity(master.up());
        world.setBlockState(master.up(), Blocks.STONE.getDefaultState(), 3);
        assertTrue(m.checkIntegrity());
        assertEquals(0, lithoBlocks());
    }

    /** 门洞里放了方块：别的都对时不成形，告诉玩家是哪一格；草这种能替换的照样成形、清掉 */
    @Test
    void doorwayMustBeClear() {
        build();
        BlockPos door = cell(1, 0, 3);
        world.setBlockState(door, Blocks.STONE.getDefaultState(), 3);
        assertFalse(hammerAligner());
        assertEquals(Collections.singletonList("youranmod.litho.form.blocked"), player.messages);
        world.setBlockState(door, Blocks.TALLGRASS.getDefaultState().withProperty(BlockTallGrass.TYPE, BlockTallGrass.EnumType.GRASS), 3);
        assertTrue(hammerAligner());
        assertTrue(world.isAirBlock(door));
        // 顶层（屋顶上面）的空格不管
        assertTrue(LithoFormation.mustBeClear(1, 2, 2));
        assertFalse(LithoFormation.mustBeClear(3, 0, 0));
    }

    /** 结构本身不对时不报空格（免得乱提示） */
    @Test
    void blockedCellNotReportedWhenStructureWrong() {
        build();
        world.setBlockState(cell(1, 0, 3), Blocks.STONE.getDefaultState(), 3);
        world.setBlockToAir(cell(0, 0, 1));
        assertFalse(hammerAligner());
        assertTrue(player.messages.isEmpty());
    }

    int droppedCount(Item item) {
        int n = 0;
        for (Object e : world.loadedEntityList) {
            if (e instanceof EntityItem && ((EntityItem) e).getItem().getItem() == item) {
                n += ((EntityItem) e).getItem().getCount();
            }
        }
        return n;
    }
}
