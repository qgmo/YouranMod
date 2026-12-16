package moe.qingu.youran.compat.ic2.guard;

/** 守卫里用到的纯计算（不碰世界），可以单独测 */
public final class GuardRules {
    /** 够得着的距离的平方：同 IC2 界面自己“离开 8 格就关”的规则（玩家脚下的位置到方块坐标） */
    public static final double REACH_SQ = 64.0;

    private GuardRules() {
    }

    /** 玩家（脚下坐标）离方块（方块坐标）是不是在够得着的范围里 */
    public static boolean withinReach(double playerX, double playerY, double playerZ, int x, int y, int z) {
        double dx = playerX - x;
        double dy = playerY - y;
        double dz = playerZ - z;
        return dx * dx + dy * dy + dz * dz <= REACH_SQ;
    }
}
