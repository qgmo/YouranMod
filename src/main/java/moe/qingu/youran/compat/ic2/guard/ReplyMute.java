package moe.qingu.youran.compat.ic2.guard;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * 替放机器的人问保护插件的那一小会儿里，不把插件的回话发给他。
 *
 * <p>机器改方块之前，{@link MachineGuard} 以放置者的身份发一次 Sponge 事件去问保护插件（他在那个保护区里有没有权限）。
 * Universe Guard 2.35 拒绝时会立刻给起因里的第一个玩家发一条快捷栏提示（“You don't have permission to do that!”），
 * 而它判断有没有权限用的也正是这个玩家，所以玩家必须留在起因里。高级采矿机每秒要问 5 个新格子，放置者就每秒收到 5 条。
 * 这一问是机器替他问的，他并没有做什么，插件这时发给他的话（同步发出的聊天包，含快捷栏提示）都不该到他那里；
 * 判断照旧，只是这几条包不发。
 *
 * <p>只认开始静音的那个线程：问保护插件在服务端主线程上同步做完，别的线程这时发给同一个玩家的包照常发。
 * 可以嵌套（结束时恢复外层）。只在服务端主线程上开始、结束。
 */
public final class ReplyMute {
    private final Supplier<Thread> currentThread;
    @Nullable
    private volatile Object target;
    @Nullable
    private volatile Thread thread;

    public ReplyMute(Supplier<Thread> currentThread) {
        this.currentThread = currentThread;
    }

    /** 开始静音发往 {@code receiver}（服务端是玩家的网络处理器）的回话；{@code receiver} 为 null 时什么都不做 */
    public Scope mute(@Nullable Object receiver) {
        Object previousTarget = target;
        Thread previousThread = thread;
        if (receiver != null) {
            thread = currentThread.get();
            target = receiver;
        }
        return () -> {
            target = previousTarget;
            thread = previousThread;
        };
    }

    /** 这条发往 {@code receiver} 的聊天包要不要丢掉 */
    public boolean drops(Object receiver) {
        Object muted = target;
        return muted != null && muted == receiver && thread == currentThread.get();
    }

    /** 一段静音；用 try-with-resources 结束 */
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
