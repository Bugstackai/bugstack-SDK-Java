package ai.bugstack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void escapesWhatJsonRequires() {
        assertEquals("\"a\\\"b\\\\c\\n\\td\\u0001\"", Json.write("a\"b\\c\n\td\u0001"));
    }

    @Test
    void writesNestedValues() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("n", 3);
        m.put("ok", true);
        m.put("none", null);
        m.put("list", Arrays.asList("x", 1.5));
        m.put("nan", Double.NaN);
        assertEquals("{\"n\":3,\"ok\":true,\"none\":null,\"list\":[\"x\",1.5],\"nan\":null}", Json.write(m));
    }

    @Test
    void keepsUnicodeAsIs() {
        assertEquals("\"café ✓\"", Json.write("café ✓"));
    }
}
