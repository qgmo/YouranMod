package moe.qingu.youran.compat.ic2.guard;

import javax.annotation.Nullable;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * 客户端要改的字段值合不合字段声明的类型。IC2 收到“改某个字段”的包后直接按名字把值写进去，不看类型和长度；
 * 写进去的值若为空、长度不对或元素类型不对，机器存盘、读盘或运行时出错。这里在写之前核对：
 * <ul>
 *     <li>空值一律不收；</li>
 *     <li>枚举字段：收范围内的序号（IC2 自己换成枚举值），或者就是这个枚举的值；</li>
 *     <li>字符串、数字、布尔字段：值的类型要一模一样；</li>
 *     <li>数组字段：值的数组类型一模一样，长度同字段里现有的数组；</li>
 *     <li>集合字段：元素都是字段声明的元素类型、没有空的；元素是枚举时不重复（所以不超过枚举值的个数），
 *     别的类型不超过 {@link PacketScanner#MAX_ARRAY} 个；字段里现在得有一个集合（IC2 是清空后整个加进去）；</li>
 *     <li>别的类型（物品、流体罐、物品格等）没有哪个可改字段在用，一律不收。</li>
 * </ul>
 * 不依赖游戏运行，可以单独测。
 */
public final class FieldValueRules {
    private FieldValueRules() {
    }

    /** 合适返回 null，否则返回原因 */
    @Nullable
    public static String check(Field field, @Nullable Object current, @Nullable Object value) {
        return check(field.getType(), field.getGenericType(), current, value);
    }

    /**
     * @param type    字段声明的类型
     * @param generic 字段声明的带泛型的类型（集合字段靠它知道元素类型）
     * @param current 字段里现在的值
     * @param value   客户端给的值（IC2 解码之后的）
     */
    @Nullable
    public static String check(Class<?> type, Type generic, @Nullable Object current, @Nullable Object value) {
        if (value == null) {
            return "空值";
        }
        if (type.isEnum()) {
            if (type.isInstance(value)) {
                return null;
            }
            if (!(value instanceof Integer)) {
                return "不是枚举序号";
            }
            int ordinal = (Integer) value;
            return ordinal >= 0 && ordinal < type.getEnumConstants().length ? null : "枚举序号越界";
        }
        if (type.isPrimitive()) {
            return value.getClass() == box(type) ? null : "类型不符";
        }
        if (type == String.class || type == Boolean.class || type == Character.class || Number.class.isAssignableFrom(type)) {
            return value.getClass() == type ? null : "类型不符";
        }
        if (type.isArray()) {
            if (value.getClass() != type) {
                return "数组类型不符";
            }
            if (current == null || Array.getLength(current) != Array.getLength(value)) {
                return "数组长度不符";
            }
            return null;
        }
        if (Collection.class.isAssignableFrom(type)) {
            return checkCollection(generic, current, value);
        }
        return "这种类型的字段不许客户端改";
    }

    @Nullable
    private static String checkCollection(Type generic, @Nullable Object current, Object value) {
        if (!(value instanceof Collection)) {
            return "不是集合";
        }
        if (!(current instanceof Collection)) {
            return "字段里没有可填的集合";
        }
        Class<?> element = elementType(generic);
        if (element == null) {
            return "集合的元素类型不明";
        }
        Collection<?> values = (Collection<?>) value;
        if (values.size() > (element.isEnum() ? element.getEnumConstants().length : PacketScanner.MAX_ARRAY)) {
            return "集合太长";
        }
        Set<Object> seen = new HashSet<>();
        for (Object o : values) {
            if (!element.isInstance(o)) {
                return "集合元素类型不符";
            }
            if (element.isEnum() && !seen.add(o)) {
                return "集合元素重复";
            }
        }
        return null;
    }

    /** 集合字段声明的元素类型（{@code List<EnumFacing>} → {@code EnumFacing}）；没写或不是一个具体的类时返回 null */
    @Nullable
    static Class<?> elementType(Type generic) {
        if (generic instanceof ParameterizedType) {
            Type[] args = ((ParameterizedType) generic).getActualTypeArguments();
            if (args.length == 1 && args[0] instanceof Class) {
                return (Class<?>) args[0];
            }
        }
        return null;
    }

    private static Class<?> box(Class<?> primitive) {
        if (primitive == int.class) {
            return Integer.class;
        }
        if (primitive == boolean.class) {
            return Boolean.class;
        }
        if (primitive == long.class) {
            return Long.class;
        }
        if (primitive == double.class) {
            return Double.class;
        }
        if (primitive == float.class) {
            return Float.class;
        }
        if (primitive == short.class) {
            return Short.class;
        }
        if (primitive == byte.class) {
            return Byte.class;
        }
        if (primitive == char.class) {
            return Character.class;
        }
        return primitive;
    }
}
