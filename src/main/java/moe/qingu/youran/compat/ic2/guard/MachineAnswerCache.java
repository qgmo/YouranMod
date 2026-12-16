package moe.qingu.youran.compat.ic2.guard;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * 机器改方块问保护插件的答案，记一阵子。采矿机在一格上一挖几十到几百个 tick、每 tick 都要先判断这一格能不能挖，泵每 tick
 * 都先模拟一次抽水，不记的话同一格会每 tick 问一次。按“维度 + 方块坐标 + 以谁的身份问”记：许的记 {@link #allowTtl}，
 * 不许的记 {@link #denyTtl}（保护区很少变，不许的记久一点；保护区撤了，过这么久机器自己接着干）。
 * 最多记 {@link #capacity} 项，满了丢最早的。时间从外面给（测试里用假时钟），这里不读真实时间。只在主线程用，方法仍加了锁。
 */
public final class MachineAnswerCache {
    private final long allowTtl;
    private final long denyTtl;
    private final int capacity;
    private final LongSupplier clock;
    private final LinkedHashMap<Key, Entry> entries = new LinkedHashMap<>();

    public MachineAnswerCache(long allowTtl, long denyTtl, int capacity, LongSupplier clock) {
        this.allowTtl = allowTtl;
        this.denyTtl = denyTtl;
        this.capacity = capacity;
        this.clock = clock;
    }

    /** 记着、还没过期的答案；没有时为 null */
    @Nullable
    public synchronized Boolean get(int dim, int x, int y, int z, @Nullable UUID actor) {
        Key key = new Key(dim, x, y, z, actor);
        Entry entry = entries.get(key);
        if (entry == null) {
            return null;
        }
        long now = clock.getAsLong();
        // 时钟往回走了也当过期，免得一条记录永远不过期
        if (now < entry.since || now - entry.since >= (entry.allowed ? allowTtl : denyTtl)) {
            entries.remove(key);
            return null;
        }
        return entry.allowed;
    }

    public synchronized void put(int dim, int x, int y, int z, @Nullable UUID actor, boolean allowed) {
        Key key = new Key(dim, x, y, z, actor);
        entries.remove(key);
        entries.put(key, new Entry(allowed, clock.getAsLong()));
        if (entries.size() > capacity) {
            Iterator<Map.Entry<Key, Entry>> it = entries.entrySet().iterator();
            it.next();
            it.remove();
        }
    }

    synchronized int size() {
        return entries.size();
    }

    private static final class Entry {
        final boolean allowed;
        final long since;

        Entry(boolean allowed, long since) {
            this.allowed = allowed;
            this.since = since;
        }
    }

    private static final class Key {
        final int dim;
        final int x;
        final int y;
        final int z;
        @Nullable
        final UUID actor;

        Key(int dim, int x, int y, int z, @Nullable UUID actor) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.actor = actor;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Key)) {
                return false;
            }
            Key k = (Key) o;
            return dim == k.dim && x == k.x && y == k.y && z == k.z && (actor == null ? k.actor == null : actor.equals(k.actor));
        }

        @Override
        public int hashCode() {
            int h = dim;
            h = 31 * h + x;
            h = 31 * h + y;
            h = 31 * h + z;
            return 31 * h + (actor == null ? 0 : actor.hashCode());
        }
    }
}
