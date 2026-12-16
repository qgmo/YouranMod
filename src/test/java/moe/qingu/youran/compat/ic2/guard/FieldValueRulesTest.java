package moe.qingu.youran.compat.ic2.guard;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 字段值的规则：照 IC2 里客户端能改的那几种字段（枚举、字符串、定长数组、枚举的列表）各造一个来测 */
class FieldValueRulesTest {
    enum Side { DOWN, UP, NORTH, SOUTH, WEST, EAST }

    enum Mode { IN, OUT, GAIN, VOLTAGE }

    /** 字段的样子同 IC2：电能表的模式、数值设置的文本框、批量合成机的合成格、加权分配器的优先方向 */
    @SuppressWarnings("unused")
    static class Machine {
        Mode mode = Mode.IN;
        String box = "";
        final String[] grid = new String[9];
        List<Side> priority = new ArrayList<>(5);
        List<Side> missing;
        @SuppressWarnings("rawtypes")
        List raw = new ArrayList();
        List<String> names = new ArrayList<>();
        int count;
        boolean flag;
        Integer boxed = 0;
        StringBuilder other = new StringBuilder();
        Object anything = "x";
    }

    static String check(String fieldName, Object value) {
        try {
            Machine m = new Machine();
            Field f = Machine.class.getDeclaredField(fieldName);
            return FieldValueRules.check(f, f.get(m), value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static void ok(String field, Object value) {
        assertNull(check(field, value));
    }

    static void bad(String field, Object value) {
        assertNotNull(check(field, value), field + " ← " + value);
    }

    @Test
    void nullIsNeverAccepted() {
        for (Field f : Machine.class.getDeclaredFields()) {
            bad(f.getName(), null);
        }
    }

    @Test
    void enumFieldTakesOrdinalInRange() {
        ok("mode", 0);
        ok("mode", 3);
        ok("mode", Mode.GAIN);
        bad("mode", 4);
        bad("mode", -1);
        bad("mode", Integer.MAX_VALUE);
        bad("mode", "IN");
        bad("mode", Side.UP);
        bad("mode", 1L);
    }

    @Test
    void scalarFieldsNeedTheExactType() {
        ok("box", "12");
        bad("box", 12);
        bad("box", new String[0]);
        ok("count", 5);
        bad("count", 5L);
        bad("count", (short) 5);
        bad("count", "5");
        ok("flag", true);
        bad("flag", 1);
        ok("boxed", 7);
        bad("boxed", 7.0);
    }

    @Test
    void arrayFieldNeedsSameTypeAndLength() {
        ok("grid", new String[9]);
        String[] withNulls = new String[9];
        withNulls[3] = "x";
        ok("grid", withNulls);
        bad("grid", new String[10]);
        bad("grid", new String[8]);
        bad("grid", new String[0]);
        bad("grid", new Object[9]);
        bad("grid", new int[9]);
        bad("grid", "x");
        bad("grid", Arrays.asList(new String[9]));
        // 字段里现在没有数组可比
        assertNotNull(FieldValueRules.check(String[].class, String[].class, null, new String[9]));
    }

    @Test
    void enumListTakesDistinctValuesOfTheDeclaredType() {
        ok("priority", Collections.emptyList());
        ok("priority", Arrays.asList(Side.UP));
        ok("priority", Arrays.asList(Side.EAST, Side.DOWN, Side.UP, Side.NORTH, Side.SOUTH));
        ok("priority", Arrays.asList(Side.values()));
        bad("priority", Arrays.asList(Side.UP, Side.UP));
        bad("priority", Arrays.asList(Side.UP, null));
        bad("priority", Arrays.asList("UP"));
        bad("priority", Arrays.asList(Mode.IN));
        bad("priority", Arrays.asList(1, 2));
        bad("priority", Arrays.asList(Side.DOWN, Side.UP, Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST, Side.UP));
        bad("priority", new Side[]{Side.UP});
        bad("priority", "UP");
    }

    @Test
    void listNeedsADeclaredElementTypeAndAnExistingList() {
        // 字段里是空的：IC2 会把客户端给的定长列表直接放进去，之后一改就出错
        bad("missing", Arrays.asList(Side.UP));
        // 没写元素类型：没法核对
        bad("raw", Arrays.asList(Side.UP));
        ok("names", Arrays.asList("a", "a"));
        bad("names", Arrays.asList("a", 1));
        List<String> many = new ArrayList<>(Collections.nCopies(PacketScanner.MAX_ARRAY, "a"));
        ok("names", many);
        many.add("a");
        bad("names", many);
    }

    @Test
    void otherFieldTypesAreNotClientWritable() {
        bad("other", new StringBuilder("x"));
        bad("anything", "x");
        bad("anything", 1);
    }

    @Test
    void elementTypeComesFromTheDeclaration() throws Exception {
        assertEquals(Side.class, FieldValueRules.elementType(Machine.class.getDeclaredField("priority").getGenericType()));
        assertNull(FieldValueRules.elementType(Machine.class.getDeclaredField("raw").getGenericType()));
        assertNull(FieldValueRules.elementType(String.class));
    }
}
