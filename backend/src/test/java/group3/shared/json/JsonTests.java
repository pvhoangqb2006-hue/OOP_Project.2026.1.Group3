package group3.shared.json;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Bộ đọc/ghi JSON dùng cho hợp đồng với dịch vụ gợi ý. */
class JsonTests {
  @Test
  void parsesAndWritesNestedValuesExactly() {
    Object value =
        Json.parse(" {\"a\":[1,-2.50,3e2,true,false,null],\"b\":{\"c\":\"x\\\"y\\u00e9\\n\"}} ");
    @SuppressWarnings("unchecked")
    var map = (Map<String, Object>) value;
    assertEquals(
        Arrays.asList(new BigDecimal("1"), new BigDecimal("-2.50"), new BigDecimal("3e2"), true, false, null),
        map.get("a"));
    assertEquals("x\"yé\n", ((Map<?, ?>) map.get("b")).get("c"));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("text", "Áo \"đẹp\"\t\u0001");
    out.put("list", List.of(1, new BigDecimal("2.50"), false));
    out.put("none", null);
    String json = Json.write(out);
    assertEquals("{\"text\":\"Áo \\\"đẹp\\\"\\t\\u0001\",\"list\":[1,2.50,false],\"none\":null}", json);
    assertEquals(out.get("text"), ((Map<?, ?>) Json.parse(json)).get("text"));
  }

  @Test
  void rejectsMalformedOrHostileInput() {
    for (String bad :
        List.of(
            "",
            "{",
            "[1,]",
            "{\"a\":1,}",
            "{\"a\":1,\"a\":2}",
            "01",
            "1.",
            "-",
            "\"\\x\"",
            "\"tab\there\"",
            "tru",
            "[1] 2",
            "{a:1}"))
      assertThrows(IllegalArgumentException.class, () -> Json.parse(bad), bad);
    assertThrows(IllegalArgumentException.class, () -> Json.parse("[".repeat(40) + "]".repeat(40)));
    assertThrows(IllegalArgumentException.class, () -> Json.write(Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> Json.write(new Object()));
  }
}
