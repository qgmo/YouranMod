package moe.qingu.youran.compat.ic2.guard;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 客户端发来的 IC2 包的预检：在交给 IC2 解码之前，照 IC2 的编码格式把整包走一遍，只读字节、不建对象。
 *
 * <p>IC2 的解码器对包里写的长度、类型、类名不设限。正常客户端发的值只有枚举序号、短字符串、方块名、最多 9 个物品的数组、
 * 最多 6 个方向的列表、几个整数的数组（各界面的可改字段、伪装器、扫描仪的查询），所以这里只放行这些形状，
 * 并且每个长度都要对得上包里实际剩下的字节：
 * <ul>
 *     <li>数组 / 集合：长度不超过 {@link #MAX_ARRAY}，且不超过剩余字节按元素最小尺寸能装下的个数；元素不占字节的类型不许成组；</li>
 *     <li>嵌套不超过 {@link #MAX_DEPTH} 层；</li>
 *     <li>字符串、NBT 里的数组与列表：长度不超过剩余字节；NBT 深度不超过 {@link #MAX_NBT_DEPTH}（同原版）；</li>
 *     <li>值的类型只许 {@link #isValueType 白名单}里的；枚举数组的类名只许 {@link #ENUM_CLASSES}；远程查询的提供者只许
 *     {@link #RPC_PROVIDERS}；</li>
 *     <li>字段名、界面事件名不超过 {@link #MAX_NAME} 字节，伪装器一类的附带数据不超过 {@link #MAX_ITEM_DATA} 个。</li>
 * </ul>
 * 通过预检的包，IC2 解码时读到的每个长度都是这里核对过的那个（两边按同一份格式走）。不依赖游戏运行，可以单独测。
 */
public final class PacketScanner {
    /** 客户端发往服务端的自定义负载最多这么多字节（原版的限制） */
    public static final int MAX_PAYLOAD = 32767;
    /** 数组 / 集合最多多少个元素：正常最多 9 个（批量合成机的合成格），伪装器的颜色数组一个面一般一两个 */
    public static final int MAX_ARRAY = 256;
    /** 数组最多套几层：正常只有 1 层 */
    public static final int MAX_DEPTH = 2;
    /** 物品附带数据最多几个：正常 4 个（伪装器） */
    public static final int MAX_ITEM_DATA = 8;
    /** 字段名、界面事件名最多多少字节：正常最长的是 14 个字母 */
    public static final int MAX_NAME = 64;
    /** 类名最多多少字节 */
    public static final int MAX_CLASS_NAME = 256;
    /** NBT 最深多少层（同原版读 NBT 时的限制） */
    public static final int MAX_NBT_DEPTH = 512;

    /** 枚举数组许用的类名 → 这个枚举有几个值（序号要在范围内）：只有加权分配器的优先方向 */
    public static final Map<String, Integer> ENUM_CLASSES;
    /** 远程查询许用的提供者：只有扫描仪“能不能扫描”这一个 */
    public static final Set<String> RPC_PROVIDERS;

    static {
        Map<String, Integer> enums = new HashMap<>();
        enums.put("net.minecraft.util.EnumFacing", 6);
        ENUM_CLASSES = Collections.unmodifiableMap(enums);
        Set<String> providers = new HashSet<>();
        providers.add("ic2.core.block.invslot.InvSlotScannable$ServerScannableCheck");
        RPC_PROVIDERS = Collections.unmodifiableSet(providers);
    }

    // 子包类型（包的第一个字节，IC2 的 SubPacketType 序号 + 1）：只列客户端能发的
    static final int P_RPC = 1;
    static final int P_TILE_EVENT = 2;
    static final int P_ITEM_EVENT = 3;
    static final int P_ITEM_DATA = 4;
    static final int P_CONTAINER_DATA = 5;
    static final int P_CONTAINER_EVENT = 6;
    static final int P_HANDHELD_DATA = 7;
    static final int P_KEY_UPDATE = 14;
    static final int P_TILE_DATA = 15;
    static final int P_REQUEST_GUI = 16;

    // 值的类型号（IC2 的 DataEncoder.EncodedType 序号）
    static final int T_NULL = 0;
    static final int T_ARRAY = 1;
    static final int T_BYTE = 2;
    static final int T_SHORT = 3;
    static final int T_INTEGER = 4;
    static final int T_LONG = 5;
    static final int T_FLOAT = 6;
    static final int T_DOUBLE = 7;
    static final int T_BOOLEAN = 8;
    static final int T_CHARACTER = 9;
    static final int T_STRING = 10;
    static final int T_ENUM = 11;
    static final int T_UUID = 12;
    static final int T_BLOCK = 13;
    static final int T_ITEM = 14;
    static final int T_TILE_ENTITY = 15;
    static final int T_ITEM_STACK = 16;
    static final int T_WORLD = 17;
    static final int T_NBT = 18;
    static final int T_RESOURCE_LOCATION = 19;
    static final int T_BLOCK_POS = 23;
    static final int T_CHUNK_POS = 24;
    static final int T_VEC3 = 25;
    static final int T_FLUID = 26;
    static final int T_COLLECTION = 37;
    static final int T_OBJECT = 38;

    /** 拒绝的原因（日志与限频按它分） */
    public enum Code {
        TOO_LARGE("包太大"),
        PACKET_TYPE("不是客户端能发的包类型"),
        TRUNCATED("内容不完整"),
        NUMBER("变长整数不合法"),
        STRING_LENGTH("字符串长度超出包的内容"),
        NAME("名字太长"),
        ARRAY_LENGTH("数组长度超限"),
        DEPTH("嵌套太深"),
        VALUE_TYPE("值的类型不在许可之列"),
        CLASS_NAME("类名不在许可之列"),
        ENUM_ORDINAL("枚举序号越界"),
        COUNT("附带数据个数超限"),
        NBT("NBT 不合法或长度超出包的内容");

        public final String text;

        Code(String text) {
            this.text = text;
        }
    }

    /** 预检没过：原因、出在包里第几个字节 */
    public static final class Violation {
        public final Code code;
        public final int offset;

        Violation(Code code, int offset) {
            this.code = code;
            this.offset = offset;
        }

        @Override
        public String toString() {
            return code.text + "（第 " + offset + " 字节）";
        }
    }

    private PacketScanner() {
    }

    /** 整包预检：通过返回 null，否则返回原因 */
    @Nullable
    public static Violation scan(byte[] data) {
        return scan(data, 0, data.length);
    }

    @Nullable
    public static Violation scan(byte[] data, int offset, int length) {
        if (length > MAX_PAYLOAD) {
            return new Violation(Code.TOO_LARGE, 0);
        }
        if (length == 0) {
            // 空包 IC2 自己不处理
            return null;
        }
        In in = new In(data, offset, offset + length);
        try {
            packet(in);
            return null;
        } catch (Reject r) {
            return new Violation(r.code, in.p - offset);
        }
    }

    /** 预检通过时走过了多少字节（IC2 解码这个包也正好读这么多）；没过返回 -1。给测试对照用 */
    static int consumed(byte[] data) {
        if (data.length == 0 || data.length > MAX_PAYLOAD) {
            return -1;
        }
        In in = new In(data, 0, data.length);
        try {
            packet(in);
            return in.p;
        } catch (Reject r) {
            return -1;
        }
    }

    /** 包类型的名字（日志用）；不认识的返回 "?" */
    public static String typeName(int firstByte) {
        switch (firstByte) {
            case P_RPC:
                return "Rpc";
            case P_TILE_EVENT:
                return "TileEntityEvent";
            case P_ITEM_EVENT:
                return "ItemEvent";
            case P_ITEM_DATA:
                return "PlayerItemData";
            case P_CONTAINER_DATA:
                return "ContainerData";
            case P_CONTAINER_EVENT:
                return "ContainerEvent";
            case P_HANDHELD_DATA:
                return "HandHeldInvData";
            case P_KEY_UPDATE:
                return "KeyUpdate";
            case P_TILE_DATA:
                return "TileEntityData";
            case P_REQUEST_GUI:
                return "RequestGUI";
            default:
                return "?";
        }
    }

    /** 这种类型的值许不许出现在客户端发来的包里（顶层的值、数组里带类型的元素都按它查） */
    public static boolean isValueType(int type) {
        return type == T_NULL || type == T_ARRAY || type == T_COLLECTION || fixedSize(type) > 0 || type == T_STRING || type == T_ENUM
                || type == T_BLOCK || type == T_ITEM || type == T_ITEM_STACK || type == T_NBT || type == T_RESOURCE_LOCATION || type == T_FLUID;
    }

    /** 定长的简单类型占几个字节；不是这类返回 0 */
    private static int fixedSize(int type) {
        switch (type) {
            case T_BYTE:
            case T_BOOLEAN:
                return 1;
            case T_SHORT:
            case T_CHARACTER:
                return 2;
            case T_INTEGER:
            case T_FLOAT:
                return 4;
            case T_LONG:
            case T_DOUBLE:
            case T_CHUNK_POS:
                return 8;
            case T_BLOCK_POS:
                return 12;
            case T_UUID:
                return 16;
            case T_VEC3:
                return 24;
            default:
                return 0;
        }
    }

    /** 这种类型当数组元素（不带类型号）时每个至少占几个字节；不许当元素类型的返回 0 */
    private static int minElementSize(int type) {
        int fixed = fixedSize(type);
        if (fixed > 0) {
            return fixed;
        }
        switch (type) {
            case T_STRING:
            case T_ENUM:
            case T_ITEM_STACK:
            case T_FLUID:
                return 1;
            case T_BLOCK:
            case T_ITEM:
            case T_RESOURCE_LOCATION:
                return 2;
            case T_NBT:
                return 4;
            default:
                return 0;
        }
    }

    private static void packet(In in) {
        int type = in.u8();
        switch (type) {
            case P_RPC: {
                in.skip(4);
                String provider = in.name(MAX_CLASS_NAME);
                if (!RPC_PROVIDERS.contains(provider)) {
                    throw new Reject(Code.CLASS_NAME);
                }
                // 参数表一定是数组
                if (in.u8() != T_ARRAY) {
                    throw new Reject(Code.VALUE_TYPE);
                }
                array(in, 1);
                break;
            }
            case P_TILE_EVENT:
                // 维度 + 坐标，事件号
                in.skip(16);
                in.skip(4);
                break;
            case P_ITEM_EVENT:
                value(in, T_ITEM_STACK, 0);
                in.skip(4);
                break;
            case P_ITEM_DATA: {
                in.skip(1);
                in.string();
                in.string();
                int count = in.varInt();
                if (count < 0 || count > MAX_ITEM_DATA) {
                    throw new Reject(Code.COUNT);
                }
                for (int i = 0; i < count; i++) {
                    typedValue(in, 0);
                }
                break;
            }
            case P_CONTAINER_DATA:
            case P_HANDHELD_DATA:
                in.skip(4);
                in.name(MAX_NAME);
                typedValue(in, 0);
                break;
            case P_CONTAINER_EVENT:
                in.skip(4);
                in.name(MAX_NAME);
                break;
            case P_KEY_UPDATE:
                in.skip(4);
                break;
            case P_TILE_DATA:
                in.skip(16);
                in.name(MAX_NAME);
                typedValue(in, 0);
                break;
            case P_REQUEST_GUI:
                if (in.u8() == 0) {
                    in.skip(16);
                }
                break;
            default:
                throw new Reject(Code.PACKET_TYPE);
        }
    }

    /** 带类型号的值 */
    private static void typedValue(In in, int depth) {
        int type = in.u8();
        if (!isValueType(type)) {
            throw new Reject(Code.VALUE_TYPE);
        }
        value(in, type, depth);
    }

    /** 已知类型的值（{@code depth}：外面已经套了几层数组） */
    private static void value(In in, int type, int depth) {
        int fixed = fixedSize(type);
        if (fixed > 0) {
            in.skip(fixed);
            return;
        }
        switch (type) {
            case T_NULL:
                break;
            case T_ARRAY:
            case T_COLLECTION:
                array(in, depth + 1);
                break;
            case T_STRING:
            case T_FLUID:
                in.string();
                break;
            case T_ENUM:
                if (in.varInt() < 0) {
                    throw new Reject(Code.ENUM_ORDINAL);
                }
                break;
            case T_BLOCK:
            case T_ITEM:
            case T_RESOURCE_LOCATION:
                in.string();
                in.string();
                break;
            case T_ITEM_STACK:
                if (in.u8() != 0) {
                    // 物品名、元数据、NBT（没有就是空类型）
                    in.string();
                    in.string();
                    in.skip(2);
                    int tagType = in.u8();
                    if (tagType == T_NBT) {
                        nbt(in);
                    } else if (tagType != T_NULL) {
                        throw new Reject(Code.VALUE_TYPE);
                    }
                }
                break;
            case T_NBT:
                nbt(in);
                break;
            default:
                throw new Reject(Code.VALUE_TYPE);
        }
    }

    /** 数组的内容（类型号已经读过）：元素类型、是否基本类型、枚举的类名、长度、元素是否各带类型号、元素 */
    private static void array(In in, int depth) {
        if (depth > MAX_DEPTH) {
            throw new Reject(Code.DEPTH);
        }
        int component = in.u8();
        in.skip(1);
        int minSize = minElementSize(component);
        if (minSize == 0 && component != T_OBJECT) {
            throw new Reject(Code.VALUE_TYPE);
        }
        int enumCount = 0;
        if (component == T_ENUM) {
            Integer known = ENUM_CLASSES.get(in.name(MAX_CLASS_NAME));
            if (known == null) {
                throw new Reject(Code.CLASS_NAME);
            }
            enumCount = known;
        }
        int length = in.varInt();
        boolean typedElements = in.u8() != 0;
        if (length < 0 || length > MAX_ARRAY) {
            throw new Reject(Code.ARRAY_LENGTH);
        }
        if (component == T_OBJECT) {
            // 元素类型不明的数组只有空的时候才会发出来（空集合）；它的元素不占字节，不许有长度
            if (length != 0) {
                throw new Reject(Code.ARRAY_LENGTH);
            }
            return;
        }
        if (typedElements) {
            if (component == T_ENUM) {
                throw new Reject(Code.VALUE_TYPE);
            }
            if (length > in.remaining()) {
                throw new Reject(Code.ARRAY_LENGTH);
            }
            for (int i = 0; i < length; i++) {
                typedValue(in, depth);
            }
            return;
        }
        if ((long) length * minSize > in.remaining()) {
            throw new Reject(Code.ARRAY_LENGTH);
        }
        for (int i = 0; i < length; i++) {
            if (component == T_ENUM) {
                int ordinal = in.varInt();
                if (ordinal < 0 || ordinal >= enumCount) {
                    throw new Reject(Code.ENUM_ORDINAL);
                }
            } else {
                value(in, component, depth);
            }
        }
    }

    /** 一个带名字的根复合标签（原版 CompressedStreamTools 的未压缩格式） */
    private static void nbt(In in) {
        if (in.u8() != 10) {
            throw new Reject(Code.NBT);
        }
        in.utf();
        nbtPayload(in, 10, 0);
    }

    private static void nbtPayload(In in, int type, int depth) {
        if (depth > MAX_NBT_DEPTH) {
            throw new Reject(Code.NBT);
        }
        switch (type) {
            case 1:
                in.skip(1);
                break;
            case 2:
                in.skip(2);
                break;
            case 3:
            case 5:
                in.skip(4);
                break;
            case 4:
            case 6:
                in.skip(8);
                break;
            case 7:
                in.skip(nbtLength(in, 1));
                break;
            case 8:
                in.utf();
                break;
            case 9: {
                int elementType = in.u8();
                int count = nbtLength(in, 1);
                if (count > 0 && (elementType < 1 || elementType > 12)) {
                    throw new Reject(Code.NBT);
                }
                for (int i = 0; i < count; i++) {
                    nbtPayload(in, elementType, depth + 1);
                }
                break;
            }
            case 10:
                for (int child = in.u8(); child != 0; child = in.u8()) {
                    if (child > 12) {
                        throw new Reject(Code.NBT);
                    }
                    in.utf();
                    nbtPayload(in, child, depth + 1);
                }
                break;
            case 11:
                in.skip(4 * nbtLength(in, 4));
                break;
            case 12:
                in.skip(8 * nbtLength(in, 8));
                break;
            default:
                throw new Reject(Code.NBT);
        }
    }

    /** NBT 里数组 / 列表的个数：不能是负的，按每个至少 {@code size} 字节算不能超过剩余字节 */
    private static int nbtLength(In in, int size) {
        int count = in.i32();
        if (count < 0 || count > in.remaining() / size) {
            throw new Reject(Code.NBT);
        }
        return count;
    }

    /** 预检没过（内部用，不带调用栈） */
    private static final class Reject extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final Code code;

        Reject(Code code) {
            super(code.name(), null, false, false);
            this.code = code;
        }
    }

    /** 只读的字节游标，读法同 IC2 的 GrowingBuffer */
    private static final class In {
        final byte[] b;
        final int end;
        int p;

        In(byte[] b, int start, int end) {
            this.b = b;
            this.p = start;
            this.end = end;
        }

        int remaining() {
            return end - p;
        }

        void skip(int n) {
            if (n < 0 || n > end - p) {
                throw new Reject(Code.TRUNCATED);
            }
            p += n;
        }

        int u8() {
            if (p >= end) {
                throw new Reject(Code.TRUNCATED);
            }
            return b[p++] & 0xFF;
        }

        int i32() {
            if (end - p < 4) {
                throw new Reject(Code.TRUNCATED);
            }
            int v = (b[p] & 0xFF) << 24 | (b[p + 1] & 0xFF) << 16 | (b[p + 2] & 0xFF) << 8 | b[p + 3] & 0xFF;
            p += 4;
            return v;
        }

        /** 变长整数：每字节低 7 位，最多 5 个字节 */
        int varInt() {
            int value = 0;
            for (int i = 0; i < 5; i++) {
                int part = u8();
                value |= (part & 0x7F) << (7 * i);
                if ((part & 0x80) == 0) {
                    return value;
                }
            }
            throw new Reject(Code.NUMBER);
        }

        /** 字符串（变长整数的字节数 + UTF-8 内容）：只核对长度、跳过内容，返回字节数 */
        int string() {
            int length = varInt();
            if (length < 0 || length > end - p) {
                throw new Reject(Code.STRING_LENGTH);
            }
            p += length;
            return length;
        }

        /** 要看内容的短字符串（字段名、类名） */
        String name(int max) {
            int length = varInt();
            if (length < 0 || length > end - p) {
                throw new Reject(Code.STRING_LENGTH);
            }
            if (length > max) {
                throw new Reject(Code.NAME);
            }
            String s = new String(b, p, length, StandardCharsets.UTF_8);
            p += length;
            return s;
        }

        /** NBT 里的字符串（2 字节的字节数 + 内容） */
        void utf() {
            if (end - p < 2) {
                throw new Reject(Code.TRUNCATED);
            }
            int length = (b[p] & 0xFF) << 8 | b[p + 1] & 0xFF;
            p += 2;
            skip(length);
        }
    }
}
