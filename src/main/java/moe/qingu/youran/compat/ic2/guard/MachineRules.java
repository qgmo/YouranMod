package moe.qingu.youran.compat.ic2.guard;

/**
 * IC2 机器自己改方块时，哪些要先问保护插件（{@link MachineGuard}）。只是规矩，不碰游戏对象，单元测试直接测。
 */
public final class MachineRules {
    /** 问过不许的格子记多久（毫秒） */
    public static final long DENY_TTL = 60_000L;
    /** 问过许的格子记多久（毫秒） */
    public static final long ALLOW_TTL = 10_000L;
    /** 最多记多少格 */
    public static final int CACHE_CAPACITY = 4096;

    private MachineRules() {
    }

    /**
     * 一次 {@code setBlockState} / {@code setBlockToAir} 要不要问：方块不变（同一个状态、空气换空气）不算改，不问；
     * 拆（换成空气）、放（往空气里放）、换（换成别的）都问。
     */
    public static boolean changes(boolean sameState, boolean targetIsAir, boolean newIsAir) {
        if (sameState) {
            return false;
        }
        return !(targetIsAir && newIsAir);
    }

    /**
     * 采矿机（普通、高级）判断“这一格能挖”之后要不要再问：IC2 已经说不能挖的不问（照原样跳过）；空气挖了也不改世界，不问；
     * 流体格采矿机自己不动，交给旁边的泵去抽，泵那边问。
     */
    public static boolean minerAsks(boolean ic2SaysMinable, boolean isAir, boolean isLiquid) {
        return ic2SaysMinable && !isAir && !isLiquid;
    }

    /** 地形转换机这一次改造的结果：蓝图说成了、且中途没有哪一格被拦，才算成；被拦过就照 IC2 改造失败处理（换个地方再试） */
    public static boolean terraformSucceeded(boolean blueprintSaysDone, boolean anyDenied) {
        return blueprintSaysDone && !anyDenied;
    }
}
