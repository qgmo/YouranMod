package moe.qingu.youran.compat.ic2.guard;

import java.util.ArrayList;
import java.util.List;

/** 守卫里用到的纯计算（不碰世界），可以单独测 */
public final class GuardRules {
    /** 够得着的距离的平方：同 IC2 界面自己“离开 8 格就关”的规则（玩家脚下的位置到方块坐标） */
    public static final double REACH_SQ = 64.0;
    /** 一次爆炸最多问多少个位置：工业 TNT（范围 13.75 格，约 1.6 万个位置）以内逐格问，更大的按格点抽样 */
    public static final int MAX_EXPLOSION_SAMPLES = 20000;

    private GuardRules() {
    }

    /** 玩家（脚下坐标）离方块（方块坐标）是不是在够得着的范围里 */
    public static boolean withinReach(double playerX, double playerY, double playerZ, int x, int y, int z) {
        double dx = playerX - x;
        double dy = playerY - y;
        double dz = playerZ - z;
        return dx * dx + dy * dy + dz * dz <= REACH_SQ;
    }

    /**
     * 一次爆炸可能波及的方块位置：以爆心所在方块为中心，各方向 {@code ceil(range)} 格的立方体里、离中心方块不超过
     * {@code range + 1.75} 格的那些（爆炸从爆心出发最远走 {@code range} 格；换成方块坐标后每个方向最多差
     * {@code ceil(range)} 格、直线距离最多多出一格的对角线）。高度限在 {@code [0, worldHeight)}。
     * 位置超过 {@code maxSamples} 个时改成隔几格取一个：步长从按球体积估的值起，往上加到个数不超过上限为止；
     * 中心那一格总在里面。
     *
     * @return 每项是 {x, y, z}
     */
    public static List<int[]> explosionSamples(double centerX, double centerY, double centerZ, double range, int worldHeight, int maxSamples) {
        int cx = floor(centerX);
        int cy = floor(centerY);
        int cz = floor(centerZ);
        double reach = Math.max(0.0, range);
        int r = (int) Math.ceil(reach);
        double limit = reach + 1.75;
        double limitSq = limit * limit;
        int step = Math.max(1, (int) Math.cbrt(4.19 * limit * limit * limit / Math.max(1, maxSamples)));
        while (countSamples(cy, r, limitSq, worldHeight, step) > maxSamples) {
            step++;
        }
        List<int[]> out = new ArrayList<>();
        int start = -lattice(r, step);
        for (int dy = start; dy <= r; dy += step) {
            int y = cy + dy;
            if (y < 0 || y >= worldHeight) {
                continue;
            }
            for (int dx = start; dx <= r; dx += step) {
                for (int dz = start; dz <= r; dz += step) {
                    if ((double) dx * dx + (double) dy * dy + (double) dz * dz <= limitSq) {
                        out.add(new int[]{cx + dx, y, cz + dz});
                    }
                }
            }
        }
        return out;
    }

    /** 不超过 r 的、步长的最大整数倍：格点从它的相反数排起，所以 0（中心）总在格点上 */
    private static int lattice(int r, int step) {
        return r / step * step;
    }

    private static long countSamples(int cy, int r, double limitSq, int worldHeight, int step) {
        long count = 0;
        int start = -lattice(r, step);
        for (int dy = start; dy <= r; dy += step) {
            int y = cy + dy;
            if (y < 0 || y >= worldHeight) {
                continue;
            }
            for (int dx = start; dx <= r; dx += step) {
                for (int dz = start; dz <= r; dz += step) {
                    if ((double) dx * dx + (double) dy * dy + (double) dz * dz <= limitSq) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
