package moe.qingu.youran.compat.ic2.guard;

import ic2.core.network.DataEncoder;
import ic2.core.network.GrowingBuffer;
import ic2.core.network.SubPacketType;
import io.netty.buffer.ByteBuf;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 拿 IC2 自己的编码器、解码器对照预检：编码器照正常客户端的写法写出来的值预检都放行；预检放行的包（包括随机改坏的），
 * IC2 的解码器读到的字节数同预检走过的一样多——两边对包的理解一致，预检核对过的长度就是解码器要用的长度。
 */
class PacketScannerIc2Test {
    @BeforeAll
    static void boot() {
        Bootstrap.register();
    }

    static byte[] bytes(GrowingBuffer buffer) {
        buffer.flip();
        ByteBuf buf = buffer.toByteBuf(false);
        byte[] out = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), out);
        return out;
    }

    /** “改界面字段”包：类型、窗口号、字段名，后面是 IC2 编码的带类型的值（同 IC2 客户端的写法） */
    static byte[] containerData(Object value) throws Exception {
        GrowingBuffer buffer = new GrowingBuffer(256);
        SubPacketType.ContainerData.writeTo(buffer);
        buffer.writeInt(3);
        buffer.writeString("field");
        DataEncoder.encode(buffer, value, true);
        return bytes(buffer);
    }

    /** 包头（类型 + 窗口号 + 字段名）的长度 */
    static final int HEADER = 1 + 4 + 1 + "field".length();

    static ItemStack tagged() {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK, 3, 2);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("title", "测试");
        tag.setIntArray("ints", new int[]{1, 2, 3});
        tag.setByteArray("bytes", new byte[]{4, 5});
        tag.setLong("long", 7L);
        tag.setDouble("double", 1.5);
        NBTTagList pages = new NBTTagList();
        pages.appendTag(new NBTTagString("a"));
        pages.appendTag(new NBTTagString("b"));
        tag.setTag("pages", pages);
        NBTTagCompound inner = new NBTTagCompound();
        inner.setTag("list", new NBTTagList());
        inner.setShort("s", (short) 9);
        tag.setTag("inner", inner);
        stack.setTagCompound(tag);
        return stack;
    }

    /** 正常客户端会发的各种值 */
    static List<Object> normalValues() {
        List<Object> values = new ArrayList<>();
        // 界面的枚举字段、文本框
        values.add(EnumFacing.SOUTH);
        values.add("12");
        values.add("");
        // 批量合成机的合成格：9 个物品，有空的、有带 NBT 的；没填过的格子是 null
        ItemStack[] grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);
        grid[0] = new ItemStack(Blocks.PLANKS, 1, 2);
        grid[4] = tagged();
        grid[8] = new ItemStack(Items.STICK, 64);
        values.add(grid);
        ItemStack[] sparse = new ItemStack[9];
        sparse[1] = new ItemStack(Items.STICK);
        sparse[2] = tagged();
        values.add(sparse);
        // 加权分配器的优先方向：0～5 个
        values.add(new ArrayList<EnumFacing>());
        values.add(new ArrayList<>(Arrays.asList(EnumFacing.UP)));
        values.add(new ArrayList<>(Arrays.asList(EnumFacing.EAST, EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH, EnumFacing.WEST)));
        // 伪装器：方块、状态的写法、朝向、颜色
        values.add(Blocks.GRASS);
        values.add("snowy=false");
        values.add(new int[]{-1, 0x7FBF55});
        values.add(new int[]{-1});
        // 扫描仪的查询参数
        values.add(new Object[]{new ItemStack(Items.DIAMOND)});
        values.add(new Object[]{tagged()});
        return values;
    }

    @Test
    void typeAndPacketNumbersMatchIc2() throws Exception {
        assertEquals(DataEncoder.EncodedType.Null.ordinal(), PacketScanner.T_NULL);
        assertEquals(DataEncoder.EncodedType.Array.ordinal(), PacketScanner.T_ARRAY);
        assertEquals(DataEncoder.EncodedType.Byte.ordinal(), PacketScanner.T_BYTE);
        assertEquals(DataEncoder.EncodedType.Short.ordinal(), PacketScanner.T_SHORT);
        assertEquals(DataEncoder.EncodedType.Integer.ordinal(), PacketScanner.T_INTEGER);
        assertEquals(DataEncoder.EncodedType.Long.ordinal(), PacketScanner.T_LONG);
        assertEquals(DataEncoder.EncodedType.Float.ordinal(), PacketScanner.T_FLOAT);
        assertEquals(DataEncoder.EncodedType.Double.ordinal(), PacketScanner.T_DOUBLE);
        assertEquals(DataEncoder.EncodedType.Boolean.ordinal(), PacketScanner.T_BOOLEAN);
        assertEquals(DataEncoder.EncodedType.Character.ordinal(), PacketScanner.T_CHARACTER);
        assertEquals(DataEncoder.EncodedType.String.ordinal(), PacketScanner.T_STRING);
        assertEquals(DataEncoder.EncodedType.Enum.ordinal(), PacketScanner.T_ENUM);
        assertEquals(DataEncoder.EncodedType.UUID.ordinal(), PacketScanner.T_UUID);
        assertEquals(DataEncoder.EncodedType.Block.ordinal(), PacketScanner.T_BLOCK);
        assertEquals(DataEncoder.EncodedType.Item.ordinal(), PacketScanner.T_ITEM);
        assertEquals(DataEncoder.EncodedType.TileEntity.ordinal(), PacketScanner.T_TILE_ENTITY);
        assertEquals(DataEncoder.EncodedType.ItemStack.ordinal(), PacketScanner.T_ITEM_STACK);
        assertEquals(DataEncoder.EncodedType.World.ordinal(), PacketScanner.T_WORLD);
        assertEquals(DataEncoder.EncodedType.NBTTagCompound.ordinal(), PacketScanner.T_NBT);
        assertEquals(DataEncoder.EncodedType.ResourceLocation.ordinal(), PacketScanner.T_RESOURCE_LOCATION);
        assertEquals(DataEncoder.EncodedType.BlockPos.ordinal(), PacketScanner.T_BLOCK_POS);
        assertEquals(DataEncoder.EncodedType.ChunkPos.ordinal(), PacketScanner.T_CHUNK_POS);
        assertEquals(DataEncoder.EncodedType.Vec3.ordinal(), PacketScanner.T_VEC3);
        assertEquals(DataEncoder.EncodedType.Fluid.ordinal(), PacketScanner.T_FLUID);
        assertEquals(DataEncoder.EncodedType.Collection.ordinal(), PacketScanner.T_COLLECTION);
        assertEquals(DataEncoder.EncodedType.Object.ordinal(), PacketScanner.T_OBJECT);

        assertEquals(SubPacketType.Rpc.getId(), PacketScanner.P_RPC);
        assertEquals(SubPacketType.TileEntityEvent.getId(), PacketScanner.P_TILE_EVENT);
        assertEquals(SubPacketType.ItemEvent.getId(), PacketScanner.P_ITEM_EVENT);
        assertEquals(SubPacketType.PlayerItemData.getId(), PacketScanner.P_ITEM_DATA);
        assertEquals(SubPacketType.ContainerData.getId(), PacketScanner.P_CONTAINER_DATA);
        assertEquals(SubPacketType.ContainerEvent.getId(), PacketScanner.P_CONTAINER_EVENT);
        assertEquals(SubPacketType.HandHeldInvData.getId(), PacketScanner.P_HANDHELD_DATA);
        assertEquals(SubPacketType.KeyUpdate.getId(), PacketScanner.P_KEY_UPDATE);
        assertEquals(SubPacketType.TileEntityData.getId(), PacketScanner.P_TILE_DATA);
        assertEquals(SubPacketType.RequestGUI.getId(), PacketScanner.P_REQUEST_GUI);
        // 预检认的包类型正好是 IC2 标成“客户端能发”的那些
        Field clientToServer = SubPacketType.class.getDeclaredField("clientToServer");
        clientToServer.setAccessible(true);
        for (SubPacketType type : SubPacketType.values()) {
            assertEquals(clientToServer.getBoolean(type), !"?".equals(PacketScanner.typeName(type.getId())), type.name());
        }
        // 许用的枚举类确实有这么多个值
        assertEquals(EnumFacing.values().length, (int) PacketScanner.ENUM_CLASSES.get(EnumFacing.class.getName()));
    }

    @Test
    void whatTheRealEncoderWritesPasses() throws Exception {
        for (Object value : normalValues()) {
            byte[] packet = containerData(value);
            PacketScanner.Violation v = PacketScanner.scan(packet);
            assertNull(v, () -> value + " → " + v);
            assertEquals(packet.length, PacketScanner.consumed(packet));
        }
    }

    @Test
    void realDecoderReadsExactlyWhatWasScanned() throws Exception {
        for (Object value : normalValues()) {
            byte[] packet = containerData(value);
            assertEquals(PacketScanner.consumed(packet) - HEADER, decodedLength(packet), String.valueOf(value));
        }
    }

    /** IC2 的解码器解这个包的值读了多少字节；解码抛异常（IC2 那边就是断开连接）返回 -1 */
    static int decodedLength(byte[] packet) {
        byte[] value = Arrays.copyOfRange(packet, HEADER, packet.length);
        GrowingBuffer in = GrowingBuffer.wrap(value);
        try {
            DataEncoder.getValue(DataEncoder.decode(in, DataEncoder.EncodedType.values()[in.readUnsignedByte()]));
        } catch (Exception e) {
            return -1;
        }
        return value.length - in.available();
    }

    /**
     * 把正常的包随机改坏（固定的随机种子，每次跑都一样）：凡是预检放行的，IC2 的解码器要么读的字节数同预检一样多，
     * 要么自己报错（断开连接）；不会出现“预检以为到这里、解码器却按别的长度读下去”。
     */
    @Test
    void mutatedPacketsNeverDisagree() throws Exception {
        Random random = new Random(20261216L);
        List<byte[]> seeds = new ArrayList<>();
        for (Object value : normalValues()) {
            seeds.add(containerData(value));
        }
        int accepted = 0;
        int agreed = 0;
        for (int round = 0; round < 40000; round++) {
            byte[] packet = seeds.get(random.nextInt(seeds.size())).clone();
            int changes = 1 + random.nextInt(3);
            for (int i = 0; i < changes; i++) {
                int at = HEADER + random.nextInt(packet.length - HEADER);
                switch (random.nextInt(4)) {
                    case 0:
                        packet[at] = (byte) random.nextInt(256);
                        break;
                    case 1:
                        packet[at] = (byte) (packet[at] + (random.nextBoolean() ? 1 : -1));
                        break;
                    case 2:
                        packet[at] = (byte) (random.nextBoolean() ? 0x7F : 0xFF);
                        break;
                    default:
                        packet = Arrays.copyOf(packet, at + random.nextInt(packet.length - at + 1));
                        break;
                }
                if (packet.length <= HEADER) {
                    break;
                }
            }
            if (packet.length <= HEADER) {
                continue;
            }
            int scanned = PacketScanner.consumed(packet);
            if (scanned < 0) {
                continue;
            }
            accepted++;
            int decoded = decodedLength(packet);
            if (decoded >= 0) {
                assertEquals(scanned - HEADER, decoded, "第 " + round + " 轮：" + Arrays.toString(packet));
                agreed++;
            }
        }
        // 确实测到了东西：有相当多改过的包仍然放行，并且解码器也解得出来
        assertTrue(accepted > 2000, "放行的太少：" + accepted);
        assertTrue(agreed > 1000, "对得上的太少：" + agreed);
    }

    @Test
    void emptyCollectionDecodesToAnEmptyList() throws Exception {
        byte[] packet = containerData(Collections.emptyList());
        assertNull(PacketScanner.scan(packet));
        assertEquals(PacketScanner.consumed(packet) - HEADER, decodedLength(packet));
    }
}
