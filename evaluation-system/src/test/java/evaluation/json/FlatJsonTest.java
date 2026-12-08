package evaluation.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.text.ParseException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FlatJsonTest {

  @Test
  void readsAFlatObject() throws Exception {
    final Map<String, Object> json = FlatJson.parseObject(
        "{\"a\": \"x\\\"y\", \"b\": -12, \"c\": true, \"d\": null, "
        + "\"e\": \"\\u0391\"}");

    assertEquals("x\"y", json.get("a"));
    assertEquals(new BigDecimal("-12"), json.get("b"));
    assertEquals(Boolean.TRUE, json.get("c"));
    assertTrue(json.containsKey("d"));
    assertNull(json.get("d"));
    assertEquals("Α", json.get("e"));
  }

  @Test
  void readsAnArrayOfObjects() throws Exception {
    final List<Map<String, Object>> list =
        FlatJson.parseObjectArray(" [ {\"a\": 1} , {} ] ");

    assertEquals(2, list.size());
    assertEquals(new BigDecimal("1"), list.get(0).get("a"));
    assertTrue(list.get(1).isEmpty());
    assertTrue(FlatJson.parseObjectArray("[]").isEmpty());
  }

  @Test
  void rejectsWhatIsNotFlat() {
    assertThrows(ParseException.class,
        () -> FlatJson.parseObject("{\"a\": {\"b\": 1}}"));
    assertThrows(ParseException.class,
        () -> FlatJson.parseObject("{\"a\": 1, \"a\": 2}"));
    assertThrows(ParseException.class,
        () -> FlatJson.parseObject("{\"a\": 1} x"));
    assertThrows(ParseException.class, () -> FlatJson.parseObject(""));
    assertThrows(ParseException.class,
        () -> FlatJson.parseObjectArray("[{\"a\": 1},]"));
    assertThrows(ParseException.class,
        () -> FlatJson.parseObjectArray("{\"a\": 1}"));
  }

  @Test
  void quotesText() {
    assertEquals("\"a \\\"b\\\" \\\\ c\\n\\u0001\"",
        FlatJson.quote("a \"b\" \\ c\n\u0001"));
    assertEquals("null", FlatJson.quote(null));
    assertEquals("\"Όροφος\"", FlatJson.quote("Όροφος"));
  }
}
