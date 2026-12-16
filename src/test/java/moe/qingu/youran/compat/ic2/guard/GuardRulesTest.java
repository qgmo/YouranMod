package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuardRulesTest {
    @Test
    void reachIsEightBlocksFromFeetToBlockCorner() {
        assertTrue(GuardRules.withinReach(0.5, 64.0, 0.5, 0, 64, 0));
        assertTrue(GuardRules.withinReach(8.0, 64.0, 0.0, 0, 64, 0));
        assertFalse(GuardRules.withinReach(8.01, 64.0, 0.0, 0, 64, 0));
        assertFalse(GuardRules.withinReach(0.0, 72.5, 0.0, 0, 64, 0));
        assertTrue(GuardRules.withinReach(-4.0, 60.0, -4.0, 0, 64, 0));
        assertFalse(GuardRules.withinReach(100000.5, 64.0, 100000.5, 0, 64, 0));
    }

    static Set<String> keys(List<int[]> samples) {
        Set<String> out = new HashSet<>();
        for (int[] p : samples) {
            assertTrue(out.add(p[0] + "," + p[1] + "," + p[2]), "重复的位置");
        }
        return out;
    }

    @Test
    void dynamiteCoversExactlyTheThreeCube() {
        // 炸药：范围 1，炸的是爆心所在方块周围 3×3×3
        Set<String> s = keys(GuardRules.explosionSamples(-307.5, 59.2, 92.5, 1.0, 256, 20000));
        assertEquals(27, s.size());
        for (int x = -309; x <= -307; x++) {
            for (int y = 58; y <= 60; y++) {
                for (int z = 91; z <= 93; z++) {
                    assertTrue(s.contains(x + "," + y + "," + z));
                }
            }
        }
    }

    @Test
    void everyBlockARayCanReachIsCovered() {
        // 从爆心（方块里任意一点）出发走不超过 range 的任何一点，所在的方块都在里面
        double range = 13.75;
        double[] c = {10.9, 70.1, -3.99};
        Set<String> s = keys(GuardRules.explosionSamples(c[0], c[1], c[2], range, 256, 20000));
        assertTrue(s.size() <= 20000);
        int n = 0;
        for (double theta = 0; theta <= Math.PI; theta += Math.PI / 40) {
            for (double phi = 0; phi < 2 * Math.PI; phi += Math.PI / 40) {
                for (double d = 0; d <= range; d += 0.25) {
                    int x = (int) Math.floor(c[0] + d * Math.sin(theta) * Math.cos(phi));
                    int y = (int) Math.floor(c[1] + d * Math.cos(theta));
                    int z = (int) Math.floor(c[2] + d * Math.sin(theta) * Math.sin(phi));
                    assertTrue(s.contains(x + "," + y + "," + z), x + "," + y + "," + z);
                    n++;
                }
            }
        }
        assertTrue(n > 100000);
    }

    @Test
    void heightIsClippedToTheWorld() {
        for (int[] p : GuardRules.explosionSamples(0.5, 2.5, 0.5, 6.0, 256, 20000)) {
            assertTrue(p[1] >= 0 && p[1] < 256);
        }
        for (int[] p : GuardRules.explosionSamples(0.5, 253.5, 0.5, 6.0, 256, 20000)) {
            assertTrue(p[1] >= 0 && p[1] < 256);
        }
        assertTrue(GuardRules.explosionSamples(0.5, 500.0, 0.5, 6.0, 256, 20000).isEmpty());
    }

    @Test
    void hugeExplosionsAreSampledWithinTheBudget() {
        // 核弹：威力 60，范围 150 格
        List<int[]> samples = GuardRules.explosionSamples(0.5, 64.5, 0.5, 150.0, 256, 20000);
        Set<String> s = keys(samples);
        assertTrue(s.size() <= 20000);
        assertTrue(s.size() > 2000, "抽样不该稀到没有意义：" + s.size());
        assertTrue(s.contains("0,64,0"), "爆心那一格总要问");
        int minX = 0;
        int maxX = 0;
        for (int[] p : samples) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
        }
        assertTrue(minX < -130 && maxX > 130, "要铺到范围的边上：" + minX + ".." + maxX);
    }

    @Test
    void zeroRangeIsJustTheCenterBlock() {
        List<int[]> samples = GuardRules.explosionSamples(-0.5, 64.0, -0.5, 0.0, 256, 20000);
        assertEquals(1, samples.size());
        assertEquals(-1, samples.get(0)[0]);
        assertEquals(64, samples.get(0)[1]);
        assertEquals(-1, samples.get(0)[2]);
    }
}
