package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {

  @Test
  void writesNestedObjectsInInsertionOrder() {
    Map<String, Object> inner = new LinkedHashMap<>();
    inner.put("count", 3);
    inner.put("ok", true);
    Map<String, Object> outer = new LinkedHashMap<>();
    outer.put("b", "x");
    outer.put("a", inner);
    outer.put("n", 12L);

    assertEquals("{\"b\":\"x\",\"a\":{\"count\":3,\"ok\":true},\"n\":12}", Json.write(outer));
  }

  @Test
  void escapesStrings() {
    assertEquals(
        "{\"k\":\"q\\\"b\\\\n\\n\\r\\t\\b\\f\\u0001é\"}",
        Json.write(Map.of("k", "q\"b\\n\n\r\t\b\f\u0001é")));
  }

  @Test
  void writesFalseAndEmptyObjects() {
    assertEquals("{\"f\":false,\"e\":{}}", Json.write(orderedOf("f", false, "e", Map.of())));
  }

  @Test
  void rejectsUnsupportedValues() {
    assertThrows(IllegalArgumentException.class, () -> Json.write(Map.of("l", List.of())));
    assertThrows(IllegalArgumentException.class, () -> Json.write(Map.of("d", 1.5)));
    assertThrows(IllegalArgumentException.class, () -> Json.write(Map.of(1, "x")));
  }

  private static Map<String, Object> orderedOf(String k1, Object v1, String k2, Object v2) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put(k1, v1);
    map.put(k2, v2);
    return map;
  }
}
