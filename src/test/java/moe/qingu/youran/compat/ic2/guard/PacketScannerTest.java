package moe.qingu.youran.compat.ic2.guard;

import moe.qingu.youran.compat.ic2.guard.PacketScanner.Code;
import moe.qingu.youran.compat.ic2.guard.PacketScanner.Violation;
import org.junit.jupiter.api.Test;

import static moe.qingu.youran.compat.ic2.guard.PacketScanner.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 预检：正常客户端会发的每种包都过；长度、嵌套、类型、类名、NBT 不对的都在读内容之前被拒 */
class PacketScannerTest {
    static final String FACING = "net.minecraft.util.EnumFacing";
    static final String SCAN_RPC = "ic2.core.block.invslot.InvSlotScannable$ServerScannableCheck";

    static void ok(Bytes b) {
        byte[] data = b.done();
        Violation v = scan(data);
        assertNull(v, () -> String.valueOf(v));
        assertEquals(data.length, consumed(data));
    }

    static void rejected(Code code, Bytes b) {
        Violation v = scan(b.done());
        assertNotNull(v, "应当被拒");
        assertEquals(code, v.code);
    }

    /** “改机器字段”包的开头：类型、维度 + 坐标、字段名 */
    static Bytes tileData(String field) {
        return new Bytes().u8(P_TILE_DATA).tile(0, 1, 64, 1).str(field);
    }

    /** 数组的头：元素类型、是否基本类型、[枚举类名]、长度、元素是否带类型 */
    static Bytes arrayHead(Bytes b, int component, boolean primitive, String enumClass, int length, boolean typed) {
        b.u8(component).u8(primitive ? 1 : 0);
        if (enumClass != null) {
            b.str(enumClass);
        }
        return b.varInt(length).u8(typed ? 1 : 0);
    }

    /** 一个带 NBT 的物品（不带类型号） */
    static Bytes stack(Bytes b, byte[] nbt) {
        b.u8(1).str("minecraft").str("stone").i16(0);
        return nbt == null ? b.u8(T_NULL) : b.u8(T_NBT).raw(nbt);
    }

    /** 根复合标签，里面是 {@code body}（不含结尾的 0） */
    static byte[] compound(Bytes body) {
        return new Bytes().u8(10).utf("").raw(body.done()).u8(0).done();
    }

    // ---- 正常客户端发的 ----

    @Test
    void emptyPacketIsLeftToIc2() {
        assertNull(scan(new byte[0]));
    }

    @Test
    void fixedShapePackets() {
        ok(new Bytes().u8(P_KEY_UPDATE).i32(5));
        ok(new Bytes().u8(P_TILE_EVENT).tile(3, -308, 58, 92).i32(-1000));
        ok(new Bytes().u8(P_REQUEST_GUI).u8(1));
        ok(new Bytes().u8(P_REQUEST_GUI).u8(0).tile(0, 200, 4, 200));
        ok(new Bytes().u8(P_CONTAINER_EVENT).i32(7).str("craft"));
    }

    @Test
    void enumAndStringFields() {
        ok(new Bytes().u8(P_CONTAINER_DATA).i32(3).str("mode").u8(T_ENUM).varInt(2));
        ok(new Bytes().u8(P_CONTAINER_DATA).i32(3).str("normalBox").u8(T_STRING).str("12"));
        ok(new Bytes().u8(P_HANDHELD_DATA).i32(3).str("nbt").u8(T_ENUM).varInt(1));
    }

    @Test
    void craftingGridOfNineStacks() {
        Bytes b = arrayHead(tileData("craftingGrid").u8(T_ARRAY), T_ITEM_STACK, false, null, 9, false);
        for (int i = 0; i < 9; i++) {
            if (i % 2 == 0) {
                b.u8(0);
            } else {
                stack(b, i == 1 ? compound(new Bytes().u8(3).utf("charge").i32(5)) : null);
            }
        }
        ok(b);
    }

    @Test
    void craftingGridWithEmptyEntriesSentAsNull() {
        Bytes b = arrayHead(tileData("craftingGrid").u8(T_ARRAY), T_ITEM_STACK, false, null, 9, true);
        for (int i = 0; i < 9; i++) {
            if (i < 3) {
                stack(b.u8(T_ITEM_STACK), null);
            } else {
                b.u8(T_NULL);
            }
        }
        ok(b);
    }

    @Test
    void priorityListOfFacings() {
        Bytes b = arrayHead(tileData("priority").u8(T_COLLECTION), T_ENUM, false, FACING, 5, false);
        for (int i = 0; i < 5; i++) {
            b.varInt(i);
        }
        ok(b);
        // 清空以后是“元素类型不明”的空数组
        ok(arrayHead(tileData("priority").u8(T_COLLECTION), T_OBJECT, false, null, 0, false));
    }

    @Test
    void obscuratorItemData() {
        Bytes b = new Bytes().u8(P_ITEM_DATA).u8(4).str("ic2").str("obscurator").varInt(4);
        b.u8(T_BLOCK).str("minecraft").str("grass");
        b.u8(T_STRING).str("snowy=false");
        b.u8(T_ENUM).varInt(1);
        arrayHead(b.u8(T_ARRAY), T_INTEGER, true, null, 2, false).i32(-1).i32(0x7FBF55);
        ok(b);
    }

    @Test
    void scannerRpcAndItemEvent() {
        Bytes rpc = new Bytes().u8(P_RPC).i32(12345).str(SCAN_RPC).u8(T_ARRAY);
        ok(stack(arrayHead(rpc, T_ITEM_STACK, false, null, 1, false), null));
        ok(stack(new Bytes().u8(P_ITEM_EVENT), null).i32(3));
    }

    @Test
    void trailingBytesAreIgnoredLikeIc2Does() {
        assertNull(scan(new Bytes().u8(P_KEY_UPDATE).i32(5).zeros(3).done()));
    }

    // ---- 上限 ----

    @Test
    void arrayLengthIsCappedAndMustFitInThePacket() {
        // 元素不占字节的数组：长度再小也不收
        rejected(Code.ARRAY_LENGTH, arrayHead(new Bytes().u8(P_CONTAINER_DATA).i32(0).str("x").u8(T_ARRAY), T_OBJECT, false, null, 1, false));
        rejected(Code.ARRAY_LENGTH, arrayHead(new Bytes().u8(P_CONTAINER_DATA).i32(0).str("x").u8(T_ARRAY), T_OBJECT, false, null, 120_000_000, false));
        // 超过上限
        rejected(Code.ARRAY_LENGTH, arrayHead(tileData("x").u8(T_ARRAY), T_BYTE, true, null, MAX_ARRAY + 1, false).zeros(MAX_ARRAY + 1));
        // 上限以内、但包里没有这么多内容：在读元素之前就拒
        rejected(Code.ARRAY_LENGTH, arrayHead(tileData("x").u8(T_ARRAY), T_INTEGER, true, null, 200, false).zeros(796));
        rejected(Code.ARRAY_LENGTH, arrayHead(tileData("x").u8(T_ARRAY), T_ITEM_STACK, false, null, 200, true).zeros(199));
        // 正好到上限、内容齐全
        ok(arrayHead(tileData("x").u8(T_ARRAY), T_BYTE, true, null, MAX_ARRAY, false).zeros(MAX_ARRAY));
        // 长度是负数（5 字节的变长整数）
        rejected(Code.ARRAY_LENGTH, tileData("x").u8(T_ARRAY).u8(T_BYTE).u8(1).raw(new byte[]{-1, -1, -1, -1, 0x0F}).u8(0));
    }

    @Test
    void nestingIsCapped() {
        // 两层：外层的元素带类型号，里面再放数组
        Bytes two = arrayHead(tileData("x").u8(T_ARRAY), T_ITEM_STACK, false, null, 1, true);
        ok(arrayHead(two.u8(T_ARRAY), T_BYTE, true, null, 1, false).u8(7));
        Bytes three = arrayHead(tileData("x").u8(T_ARRAY), T_ITEM_STACK, false, null, 1, true);
        arrayHead(three.u8(T_ARRAY), T_ITEM_STACK, false, null, 1, true);
        rejected(Code.DEPTH, arrayHead(three.u8(T_ARRAY), T_BYTE, true, null, 1, false).u8(7));
    }

    @Test
    void stringsMustFitInThePacket() {
        rejected(Code.STRING_LENGTH, new Bytes().u8(P_CONTAINER_DATA).i32(0).str("x").u8(T_STRING).varInt(1000).zeros(10));
        rejected(Code.STRING_LENGTH, new Bytes().u8(P_CONTAINER_DATA).i32(0).str("x").u8(T_STRING).raw(new byte[]{-1, -1, -1, -1, 0x0F}));
        rejected(Code.STRING_LENGTH, new Bytes().u8(P_CONTAINER_EVENT).i32(0).varInt(2_000_000_000));
        // 字段名、事件名另有上限
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i <= MAX_NAME; i++) {
            longName.append('a');
        }
        rejected(Code.NAME, new Bytes().u8(P_CONTAINER_EVENT).i32(0).str(longName.toString()));
        ok(new Bytes().u8(P_CONTAINER_EVENT).i32(0).str(longName.substring(1)));
        // 变长整数超过 5 个字节
        rejected(Code.NUMBER, new Bytes().u8(P_CONTAINER_EVENT).i32(0).raw(new byte[]{-1, -1, -1, -1, -1, 1}));
    }

    @Test
    void itemDataCountIsCapped() {
        Bytes b = new Bytes().u8(P_ITEM_DATA).u8(0).str("a").str("b").varInt(MAX_ITEM_DATA + 1);
        for (int i = 0; i <= MAX_ITEM_DATA; i++) {
            b.u8(T_NULL);
        }
        rejected(Code.COUNT, b);
        rejected(Code.COUNT, new Bytes().u8(P_ITEM_DATA).u8(0).str("a").str("b").varInt(2_000_000_000));
    }

    @Test
    void truncatedPackets() {
        rejected(Code.TRUNCATED, new Bytes().u8(P_KEY_UPDATE).u8(0));
        rejected(Code.TRUNCATED, new Bytes().u8(P_TILE_EVENT).tile(0, 0, 0, 0));
        rejected(Code.TRUNCATED, new Bytes().u8(P_REQUEST_GUI).u8(0).i32(0));
        rejected(Code.TRUNCATED, new Bytes().u8(P_CONTAINER_DATA).i32(0).str("mode"));
    }

    @Test
    void oversizedPayload() {
        Violation v = scan(new byte[MAX_PAYLOAD + 1]);
        assertNotNull(v);
        assertEquals(Code.TOO_LARGE, v.code);
    }

    // ---- 白名单 ----

    @Test
    void onlyClientPacketTypes() {
        for (int type = 0; type < 256; type++) {
            boolean client = type == P_RPC || type == P_TILE_EVENT || type == P_ITEM_EVENT || type == P_ITEM_DATA || type == P_CONTAINER_DATA
                    || type == P_CONTAINER_EVENT || type == P_HANDHELD_DATA || type == P_KEY_UPDATE || type == P_TILE_DATA || type == P_REQUEST_GUI;
            Violation v = scan(new Bytes().u8(type).zeros(64).done());
            assertEquals(client, v == null || v.code != Code.PACKET_TYPE, "类型 " + type);
            assertEquals(client, !"?".equals(typeName(type)));
        }
    }

    @Test
    void valueTypesOutsideTheWhitelist() {
        // 方块实体、世界（会去碰世界）、档案、流体罐、物品格、自定义类型、对象……都不收
        for (int type : new int[]{T_TILE_ENTITY, T_WORLD, 20, 21, 22, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, T_OBJECT, 39, 255}) {
            assertFalse(isValueType(type));
            rejected(Code.VALUE_TYPE, new Bytes().u8(P_CONTAINER_DATA).i32(0).str("x").u8(type).zeros(64));
            if (type != T_OBJECT) {
                rejected(Code.VALUE_TYPE, arrayHead(tileData("x").u8(T_ARRAY), type, false, null, 0, false).zeros(64));
            }
        }
        // 数组的元素类型不能是“空”“数组”“集合”（它们的类名由包里给）
        for (int type : new int[]{T_NULL, T_ARRAY, T_COLLECTION}) {
            assertTrue(isValueType(type));
            rejected(Code.VALUE_TYPE, tileData("x").u8(T_ARRAY).u8(type).u8(0).str("[I").varInt(1).u8(0).zeros(16));
        }
        // 物品的 NBT 位置只能是“空”或 NBT
        rejected(Code.VALUE_TYPE, new Bytes().u8(P_ITEM_EVENT).u8(1).str("a").str("b").i16(0).u8(T_STRING).str("x").i32(0));
        // 远程查询的参数必须是数组
        rejected(Code.VALUE_TYPE, new Bytes().u8(P_RPC).i32(1).str(SCAN_RPC).u8(T_STRING).str("x"));
    }

    @Test
    void classNamesOutsideTheWhitelist() {
        rejected(Code.CLASS_NAME, arrayHead(tileData("priority").u8(T_COLLECTION), T_ENUM, false, "net.minecraft.util.EnumHand", 1, false).varInt(0));
        rejected(Code.CLASS_NAME, arrayHead(tileData("priority").u8(T_COLLECTION), T_ENUM, false, "java.lang.Runtime", 0, false));
        rejected(Code.CLASS_NAME, arrayHead(new Bytes().u8(P_RPC).i32(1).str("ic2.core.IC2").u8(T_ARRAY), T_ITEM_STACK, false, null, 0, false));
        assertEquals(1, ENUM_CLASSES.size());
        assertEquals(1, RPC_PROVIDERS.size());
    }

    @Test
    void enumOrdinalsMustBeInRange() {
        rejected(Code.ENUM_ORDINAL, arrayHead(tileData("priority").u8(T_COLLECTION), T_ENUM, false, FACING, 1, false).varInt(6));
        rejected(Code.ENUM_ORDINAL, arrayHead(tileData("priority").u8(T_COLLECTION), T_ENUM, false, FACING, 1, false).raw(new byte[]{-1, -1, -1, -1, 0x0F}));
        rejected(Code.ENUM_ORDINAL, new Bytes().u8(P_CONTAINER_DATA).i32(0).str("mode").u8(T_ENUM).raw(new byte[]{-1, -1, -1, -1, 0x0F}));
        // 枚举数组的元素不会各带类型号
        rejected(Code.VALUE_TYPE, arrayHead(tileData("priority").u8(T_COLLECTION), T_ENUM, false, FACING, 1, true).u8(T_ENUM).varInt(0));
    }

    // ---- NBT ----

    static void nbtOk(byte[] nbt) {
        ok(stack(new Bytes().u8(P_ITEM_EVENT), nbt).i32(0));
    }

    static void nbtRejected(byte[] nbt) {
        rejected(Code.NBT, stack(new Bytes().u8(P_ITEM_EVENT), nbt).i32(0));
    }

    @Test
    void nbtOfEveryTagType() {
        Bytes body = new Bytes();
        body.u8(1).utf("b").u8(1).u8(2).utf("s").i16(2).u8(3).utf("i").i32(3).u8(4).utf("l").zeros(8);
        body.u8(5).utf("f").zeros(4).u8(6).utf("d").zeros(8);
        body.u8(7).utf("bytes").i32(3).zeros(3);
        body.u8(8).utf("名字").utf("中文");
        body.u8(9).utf("list").u8(10).i32(2).u8(3).utf("x").i32(1).u8(0).u8(0);
        body.u8(9).utf("empty").u8(0).i32(0);
        body.u8(10).utf("inner").u8(1).utf("y").u8(0).u8(0);
        body.u8(11).utf("ints").i32(2).zeros(8);
        body.u8(12).utf("longs").i32(2).zeros(16);
        nbtOk(compound(body));
    }

    @Test
    void nbtArrayLengthsMustFitInThePacket() {
        // 各种数组：写一个很大的长度、后面没有内容
        nbtRejected(compound(new Bytes().u8(7).utf("a").i32(0x7FFFFFFF)));
        nbtRejected(compound(new Bytes().u8(7).utf("a").i32(0x20000000)));
        nbtRejected(compound(new Bytes().u8(7).utf("a").i32(-1)));
        nbtRejected(compound(new Bytes().u8(11).utf("a").i32(0x08000000)));
        nbtRejected(compound(new Bytes().u8(11).utf("a").i32(5).zeros(8)));
        nbtRejected(compound(new Bytes().u8(12).utf("a").i32(0x10000000)));
        nbtRejected(compound(new Bytes().u8(9).utf("a").u8(1).i32(0x7FFFFFFF)));
        nbtRejected(compound(new Bytes().u8(9).utf("a").u8(1).i32(-5)));
        // 列表有元素却没有元素类型、元素类型不认识
        nbtRejected(compound(new Bytes().u8(9).utf("a").u8(0).i32(1)));
        nbtRejected(compound(new Bytes().u8(9).utf("a").u8(13).i32(1).zeros(4)));
        // 标签类型不认识
        nbtRejected(compound(new Bytes().u8(13).utf("a").zeros(4)));
    }

    @Test
    void nbtRootMustBeACompound() {
        nbtRejected(new Bytes().u8(0).done());
        nbtRejected(new Bytes().u8(7).utf("").i32(0x7FFFFFFF).done());
        nbtRejected(new Bytes().u8(8).utf("").utf("x").done());
    }

    @Test
    void nbtDepthIsCapped() {
        nbtOk(nested(MAX_NBT_DEPTH));
        nbtRejected(nested(MAX_NBT_DEPTH + 1));
    }

    /** {@code depth} 层套着的复合标签 */
    static byte[] nested(int depth) {
        Bytes b = new Bytes().u8(10).utf("");
        for (int i = 0; i < depth; i++) {
            b.u8(10).utf("c");
        }
        return b.zeros(depth + 1).done();
    }

    @Test
    void truncatedNbtIsRejectedNotOverread() {
        byte[] full = compound(new Bytes().u8(8).utf("k").utf("value"));
        for (int cut = 1; cut < full.length; cut++) {
            byte[] part = java.util.Arrays.copyOf(full, cut);
            Violation v = scan(new Bytes().u8(P_ITEM_EVENT).u8(1).str("a").str("b").i16(0).u8(T_NBT).raw(part).done());
            assertNotNull(v, "截到 " + cut);
        }
    }
}
