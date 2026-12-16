package moe.qingu.youran.logic.handheld;

/**
 * IC2 手持物品界面（工具箱、收容箱、扫描仪等）开着时，那件容器物品被别处减成了 0 个：保存时怎么收尾的判断。
 * 只有判断与算数，不碰游戏里的类；动手的在 {@code compat.ic2.HandHeldRescue}。
 *
 * <p>IC2 每次改动界面里的东西都会把全部内容写进容器物品的数据，所以“已经存进去的”内容随那件物品走：物品是被移走的
 * （丢出去、放进展示框、被整理挪了位置，都是复制一份再把原来的减成 0），内容在那份复制品里；物品是被真的删掉的（/clear），
 * 内容本来就该一起没。这两种都不能再掉一份出来，不然就是刷物品。只有“还没存进去的”（这次保存正要写的改动）哪里都没有，掉在玩家脚下。
 */
public final class VanishedContainer {
    /** 这次保存怎么办 */
    public enum Action {
        /** 不归这里管，照 IC2 原来的走 */
        PASS,
        /** 头一次发现容器物品没了：没存进去的掉出来，界面清空、收尾 */
        FIRST,
        /** 已经收过尾，界面关掉之前又有东西放进来：都掉出来 */
        FLUSH
    }

    private VanishedContainer() {
    }

    /**
     * @param simulating     是不是在服务端逻辑里（IC2 的 {@code isSimulating()}；客户端那边 IC2 自己就不保存）
     * @param handledBefore  这个界面之前已经按“容器物品没了”收过尾
     * @param cleared        IC2 自己已经把这个界面清空（丢出去、点击移走这些它自己处理了的情况）
     * @param containerEmpty 容器物品现在是不是空的（数量 0）
     */
    public static Action decide(boolean simulating, boolean handledBefore, boolean cleared, boolean containerEmpty) {
        if (!simulating) {
            return Action.PASS;
        }
        if (handledBefore) {
            return Action.FLUSH;
        }
        if (cleared || !containerEmpty) {
            return Action.PASS;
        }
        return Action.FIRST;
    }

    /**
     * 界面是不是该“封住”（不让取放、点击不执行）：服务端逻辑里，容器物品已经不在开界面的玩家身上
     * （照 IC2 自己的判据：鼠标和物品栏里都找不到那件；容器物品成了 0 个也算）。
     *
     * <p>为什么要封：从容器物品离开玩家到界面关掉之间（至多同一 tick 里排在后面的包），界面里的东西还拿得出来，
     * 而被移走的那件物品的数据里还留着同样的东西——拿出来就是多一份。修之前这种情况以崩服收场，修之后不崩了，所以必须拦。
     *
     * @param simulating        是不是在服务端逻辑里
     * @param containerOnPlayer 容器物品还在不在玩家身上（IC2 的 {@code getPlayerInventoryIndex() >= -1}）
     */
    public static boolean sealed(boolean simulating, boolean containerOnPlayer) {
        return simulating && !containerOnPlayer;
    }

    /**
     * 界面里一格的东西有多少件还没存进容器物品的数据。
     *
     * @param key        这一格现在是什么（判断“同一种东西”用 {@code equals}）；{@code count} 不大于 0 时不看
     * @param count      这一格现在有几件
     * @param savedKey   容器物品的数据里这一格存的是什么；没存东西时为 null
     * @param savedCount 存的件数
     * @return 没存进去的件数：存的是同一种就只算多出来的，存的是别的或没存就整格都算
     */
    public static <K> int unsaved(K key, int count, K savedKey, int savedCount) {
        if (count <= 0) {
            return 0;
        }
        if (savedKey == null || savedCount <= 0 || !savedKey.equals(key)) {
            return count;
        }
        return Math.max(0, count - savedCount);
    }

    /**
     * 日志里的那句话。
     *
     * @param first         头一次发现（{@link Action#FIRST}）还是之后又放进东西（{@link Action#FLUSH}）
     * @param slotsLeft     界面里还有东西的格数（收尾之前）
     * @param droppedStacks 掉在玩家脚下的组数
     * @param droppedItems  掉在玩家脚下的件数
     * @param savedKnown    知不知道容器物品的数据里存了什么（不知道时什么都不掉）
     */
    public static String describe(boolean first, String player, String type, int slotsLeft, int droppedStacks, int droppedItems,
                                  boolean savedKnown) {
        StringBuilder sb = new StringBuilder();
        if (first) {
            sb.append("IC2 手持物品界面的容器物品没了（数量成了 0）：玩家 ").append(player).append("，界面 ").append(type)
                    .append("，里面还有 ").append(slotsLeft).append(" 格东西。");
            if (!savedKnown) {
                sb.append("那件物品上没有数据，分不清哪些已经存进去，什么都不掉。界面已清空收尾，不抛 IC2 原来的崩溃报告。");
                return sb.toString();
            }
            if (slotsLeft > 0) {
                sb.append("已经存进那件物品数据的随它走，不另外掉出（物品只是被移走时会多出一份）；");
            }
        } else {
            sb.append("IC2 手持物品界面的容器物品已经没了，之后又有东西放进界面：玩家 ").append(player).append("，界面 ").append(type).append("。");
        }
        if (droppedStacks > 0) {
            sb.append("还没存进去的 ").append(droppedStacks).append(" 组共 ").append(droppedItems).append(" 件掉在玩家脚下。");
        } else {
            sb.append("没有还没存进去的东西，什么都没掉。");
        }
        if (first) {
            sb.append("界面已清空收尾，不抛 IC2 原来的崩溃报告。");
        }
        return sb.toString();
    }
}
