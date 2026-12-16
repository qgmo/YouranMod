package moe.qingu.youran.compat.ic2.guard;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** 测试里拼 IC2 包的小工具（写法同 IC2 的 GrowingBuffer） */
final class Bytes {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    Bytes u8(int v) {
        out.write(v);
        return this;
    }

    Bytes i16(int v) {
        out.write(v >> 8);
        out.write(v);
        return this;
    }

    Bytes i32(int v) {
        out.write(v >> 24);
        out.write(v >> 16);
        out.write(v >> 8);
        out.write(v);
        return this;
    }

    Bytes varInt(int v) {
        while ((v & ~0x7F) != 0) {
            out.write(v & 0x7F | 0x80);
            v >>>= 7;
        }
        out.write(v);
        return this;
    }

    Bytes str(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        varInt(b.length);
        out.write(b, 0, b.length);
        return this;
    }

    /** NBT 里的字符串：2 字节长度 + 内容 */
    Bytes utf(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        i16(b.length);
        out.write(b, 0, b.length);
        return this;
    }

    Bytes raw(byte[] b) {
        out.write(b, 0, b.length);
        return this;
    }

    Bytes zeros(int n) {
        for (int i = 0; i < n; i++) {
            out.write(0);
        }
        return this;
    }

    /** 维度 + 坐标 */
    Bytes tile(int dim, int x, int y, int z) {
        return i32(dim).i32(x).i32(y).i32(z);
    }

    byte[] done() {
        return out.toByteArray();
    }
}
