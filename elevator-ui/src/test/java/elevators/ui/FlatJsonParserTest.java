package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.text.ParseException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FlatJsonParserTest {

  private static void assertRejected(final String json) {
    assertThrows(ParseException.class, () -> FlatJsonParser.parse(json),
        json);
  }

  @Test
  void answerOfTheCentralSystemIsRead() throws ParseException {
    final Map<String, Object> answer = FlatJsonParser.parse(
        "{\"requestId\": \"R-000001\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \"A\"}");
    assertEquals(Map.of("requestId", "R-000001", "status", "ASSIGNED",
        "elevator", "A"), answer);
  }

  @Test
  void nullValueIsReadAsPresentAndNull() throws ParseException {
    final Map<String, Object> answer =
        FlatJsonParser.parse("{\"elevator\": null}");
    assertTrue(answer.containsKey("elevator"));
    assertNull(answer.get("elevator"));
  }

  @Test
  void numbersAndBooleansAreReadWithTheirType() throws ParseException {
    final Map<String, Object> answer = FlatJsonParser.parse(
        "{\"a\": 0, \"b\": -12.5e3, \"c\": true, \"d\": false}");
    assertEquals(new BigDecimal("0"), answer.get("a"));
    assertEquals(new BigDecimal("-12.5e3"), answer.get("b"));
    assertEquals(Boolean.TRUE, answer.get("c"));
    assertEquals(Boolean.FALSE, answer.get("d"));
  }

  @Test
  void membersKeepTheirOrder() throws ParseException {
    final Map<String, Object> answer =
        FlatJsonParser.parse("{\"z\": 1, \"a\": 2, \"m\": 3}");
    assertEquals(List.of("z", "a", "m"), List.copyOf(answer.keySet()));
  }

  @Test
  void emptyObjectGivesNoMembers() throws ParseException {
    assertEquals(Map.of(), FlatJsonParser.parse(" { } "));
  }

  @Test
  void whitespaceAroundEveryTokenIsSkipped() throws ParseException {
    assertEquals(Map.of("a", "b"),
        FlatJsonParser.parse("\r\n\t{ \"a\" \n:\t\"b\" \r\n}\n"));
  }

  @Test
  void escapesInStringsAreDecoded() throws ParseException {
    final Map<String, Object> answer = FlatJsonParser.parse(
        "{\"s\": \"q\\\" b\\\\ s\\/ \\b\\f\\n\\r\\t \\u00C9\\u03a9\"}");
    assertEquals("q\" b\\ s/ \b\f\n\r\t ÉΩ", answer.get("s"));
  }

  @Test
  void textInUtf8IsKeptAsItIs() throws ParseException {
    assertEquals(Map.of("error", "Ο όροφος 9 δεν υπάρχει."),
        FlatJsonParser.parse("{\"error\": \"Ο όροφος 9 δεν υπάρχει.\"}"));
  }

  @Test
  void textThatIsNotAnObjectIsRejected() {
    assertRejected("");
    assertRejected("null");
    assertRejected("\"R-000001\"");
    assertRejected("<html></html>");
  }

  @Test
  void textAfterTheObjectIsRejected() {
    assertRejected("{} {}");
    assertRejected("{\"a\": 1} x");
  }

  @Test
  void unfinishedObjectIsRejected() {
    assertRejected("{");
    assertRejected("{\"a\"");
    assertRejected("{\"a\":");
    assertRejected("{\"a\": 1");
    assertRejected("{\"a\": 1,");
  }

  @Test
  void missingColonOrCommaIsRejected() {
    assertRejected("{\"a\" 1}");
    assertRejected("{\"a\": 1 \"b\": 2}");
  }

  @Test
  void trailingCommaIsRejected() {
    assertRejected("{\"a\": 1,}");
  }

  @Test
  void keyWithoutQuotesIsRejected() {
    assertRejected("{a: 1}");
  }

  @Test
  void keyThatAppearsTwiceIsRejected() {
    assertRejected("{\"status\": \"WAITING\", \"status\": \"ASSIGNED\"}");
  }

  @Test
  void nestedObjectOrArrayIsRejected() {
    assertRejected("{\"a\": {\"b\": 1}}");
    assertRejected("{\"a\": [1, 2]}");
  }

  @Test
  void valueThatIsNotJsonIsRejected() {
    assertRejected("{\"a\": }");
    assertRejected("{\"a\": True}");
    assertRejected("{\"a\": undefined}");
    assertRejected("{\"a\": 'b'}");
  }

  @Test
  void numberNotWrittenAsJsonIsRejected() {
    assertRejected("{\"a\": 01}");
    assertRejected("{\"a\": +1}");
    assertRejected("{\"a\": .5}");
    assertRejected("{\"a\": 1.}");
    assertRejected("{\"a\": -}");
  }

  @Test
  void unfinishedStringIsRejected() {
    assertRejected("{\"a\": \"b}");
  }

  @Test
  void controlCharacterInsideStringIsRejected() {
    assertRejected("{\"a\": \"line\nbreak\"}");
  }

  @Test
  void unknownEscapeIsRejected() {
    assertRejected("{\"a\": \"\\x41\"}");
  }

  @Test
  void unicodeEscapeWithoutFourHexDigitsIsRejected() {
    assertRejected("{\"a\": \"\\u12G4\"}");
    assertRejected("{\"a\": \"\\u12\"}");
  }

  @Test
  void rejectionSaysWhereTheProblemIs() {
    final ParseException thrown = assertThrows(ParseException.class,
        () -> FlatJsonParser.parse("{\"a\" 1}"));
    assertEquals(5, thrown.getErrorOffset());
    assertEquals("Expected ':' at position 5.", thrown.getMessage());
  }
}
