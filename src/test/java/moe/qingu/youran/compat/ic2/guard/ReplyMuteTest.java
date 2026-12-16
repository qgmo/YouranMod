package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 替放置者问保护插件时的回话静音：“当前线程”由外面给（这里用两个没启动的线程对象当身份），不起线程 */
class ReplyMuteTest {
    final Thread main = new Thread("主线程替身");
    final Thread other = new Thread("别的线程替身");
    Thread current = main;
    final ReplyMute mute = new ReplyMute(() -> current);
    final Object alice = new Object();
    final Object bob = new Object();

    @Test
    void nothingIsDroppedOutsideAQuestion() {
        assertFalse(mute.drops(alice));
        assertFalse(mute.drops(bob));
    }

    @Test
    void onlyTheAskedPlayerIsMutedAndOnlyWhileAsking() {
        try (ReplyMute.Scope ignored = mute.mute(alice)) {
            assertTrue(mute.drops(alice));
            assertFalse(mute.drops(bob));
        }
        assertFalse(mute.drops(alice));
    }

    @Test
    void askingWithoutAPlayerMutesNobody() {
        try (ReplyMute.Scope ignored = mute.mute(null)) {
            assertFalse(mute.drops(alice));
        }
    }

    @Test
    void packetsFromOtherThreadsStillGoThrough() {
        try (ReplyMute.Scope ignored = mute.mute(alice)) {
            current = other;
            assertFalse(mute.drops(alice));
            current = main;
            assertTrue(mute.drops(alice));
        }
    }

    @Test
    void nestedQuestionsRestoreTheOuterOne() {
        try (ReplyMute.Scope outer = mute.mute(alice)) {
            try (ReplyMute.Scope inner = mute.mute(bob)) {
                assertTrue(mute.drops(bob));
                assertFalse(mute.drops(alice));
            }
            assertTrue(mute.drops(alice));
            try (ReplyMute.Scope inner = mute.mute(null)) {
                // 里面那一问不带玩家：外层的静音照旧
                assertTrue(mute.drops(alice));
            }
        }
        assertFalse(mute.drops(alice));
        assertFalse(mute.drops(bob));
    }

    @Test
    void anExceptionWhileAskingStillEndsTheMute() {
        try (ReplyMute.Scope ignored = mute.mute(alice)) {
            throw new IllegalStateException("保护插件出错");
        } catch (IllegalStateException expected) {
            // 同 MachineGuard：出错由外面处理
        }
        assertFalse(mute.drops(alice));
    }
}
