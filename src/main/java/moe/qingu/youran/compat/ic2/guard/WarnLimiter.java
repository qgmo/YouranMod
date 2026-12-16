package moe.qingu.youran.compat.ic2.guard;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * 日志限频：同一个玩家、同一种原因，{@link #interval} 毫秒内只让记一条。时间从外面给（测试里用假时钟），
 * 这里不读真实时间。网络线程和主线程都会用，方法加了锁。最多记 {@link #capacity} 项，满了丢最早的。
 */
public final class WarnLimiter {
    private final long interval;
    private final int capacity;
    private final LongSupplier clock;
    private final LinkedHashMap<String, Long> last = new LinkedHashMap<>();

    public WarnLimiter(long interval, int capacity, LongSupplier clock) {
        this.interval = interval;
        this.capacity = capacity;
        this.clock = clock;
    }

    /** 这一条能不能记：能就顺便记下时间 */
    public synchronized boolean tryAcquire(String who, String reason) {
        long now = clock.getAsLong();
        String key = who + '\n' + reason;
        Long before = last.get(key);
        if (before != null && now >= before && now - before < interval) {
            return false;
        }
        // 重新放到最后，满了从最早的丢起
        last.remove(key);
        last.put(key, now);
        if (last.size() > capacity) {
            Iterator<Map.Entry<String, Long>> it = last.entrySet().iterator();
            it.next();
            it.remove();
        }
        return true;
    }

    synchronized int size() {
        return last.size();
    }
}
