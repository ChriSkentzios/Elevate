package elevators.ui;

import java.math.BigDecimal;
import java.text.ParseException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Reads the small JSON objects that the central system answers with, so
 * that no JSON library is needed.
 *
 * <p>Only a flat object is accepted: every value is a string, a number,
 * {@code true}, {@code false} or {@code null}. A nested object or array is
 * rejected, because none of the agreed answers has one. In the returned
 * map a string is a {@link String}, a number a {@link BigDecimal},
 * {@code true} and {@code false} a {@link Boolean}, and {@code null} a
 * null value.
 *
 * <p>Anything that is not such an object, including a key that appears
 * twice, is rejected with a {@link ParseException}.
 */
final class FlatJsonParser {

  /** A JSON number, as RFC 8259 defines it. */
  private static final Pattern NUMBER =
      Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?");

  private static final String HEX_DIGITS = "0123456789abcdef";

  private static final int HEX_RADIX = 16;

  private static final int UNICODE_ESCAPE_LENGTH = 4;

  /** Characters below this one must be escaped inside a JSON string. */
  private static final char FIRST_PLAIN_CHARACTER = ' ';

  private final String text;

  /** Index of the next character to read. */
  private int position;

  private FlatJsonParser(final String json) {
    this.text = json;
    this.position = 0;
  }

  /**
   * Reads a JSON text that holds one flat object.
   *
   * @param json The JSON text.
   * @return The object's members in the order they appear; read-only.
   * @throws ParseException If the text is not one flat JSON object.
   */
  static Map<String, Object> parse(final String json) throws ParseException {
    final FlatJsonParser parser = new FlatJsonParser(json);
    final Map<String, Object> members = parser.readObject();
    parser.skipWhitespace();
    if (!parser.atEnd()) {
      throw parser.error("Unexpected text after the object");
    }
    return Collections.unmodifiableMap(members);
  }

  private Map<String, Object> readObject() throws ParseException {
    skipWhitespace();
    expect('{');
    final Map<String, Object> members = new LinkedHashMap<>();
    skipWhitespace();
    if (skip('}')) {
      return members;
    }
    do {
      skipWhitespace();
      final String key = readString();
      skipWhitespace();
      expect(':');
      skipWhitespace();
      final Object value = readValue();
      if (members.containsKey(key)) {
        throw error("Key \"" + key + "\" appears twice");
      }
      members.put(key, value);
      skipWhitespace();
    } while (skip(','));
    expect('}');
    return members;
  }

  private Object readValue() throws ParseException {
    if (isNext('"')) {
      return readString();
    }
    final int start = position;
    while (!atEnd() && isTokenCharacter(text.charAt(position))) {
      position++;
    }
    final String token = text.substring(start, position);
    switch (token) {
      case "true":
        return Boolean.TRUE;
      case "false":
        return Boolean.FALSE;
      case "null":
        return null;
      default:
        if (NUMBER.matcher(token).matches()) {
          return new BigDecimal(token);
        }
        // Also an object or array: they start with a character that is
        // not part of any token, so the token is empty.
        throw error("Expected a string, number, true, false or null");
    }
  }

  private String readString() throws ParseException {
    expect('"');
    final StringBuilder value = new StringBuilder();
    while (true) {
      final char c = next();
      if (c == '"') {
        return value.toString();
      }
      if (c == '\\') {
        value.append(readEscape());
      } else if (c < FIRST_PLAIN_CHARACTER) {
        throw error("Unescaped control character in a string");
      } else {
        value.append(c);
      }
    }
  }

  private char readEscape() throws ParseException {
    final char c = next();
    return switch (c) {
      case '"', '\\', '/' -> c;
      case 'b' -> '\b';
      case 'f' -> '\f';
      case 'n' -> '\n';
      case 'r' -> '\r';
      case 't' -> '\t';
      case 'u' -> readUnicodeEscape();
      default -> throw error("Unknown escape \\" + c);
    };
  }

  /**
   * Reads the four hex digits after a backslash and u. A character
   * outside the Basic Multilingual Plane comes as two such escapes, one
   * per UTF-16 surrogate, so each one is read as one Java char.
   */
  private char readUnicodeEscape() throws ParseException {
    int code = 0;
    for (int i = 0; i < UNICODE_ESCAPE_LENGTH; i++) {
      final int digit = HEX_DIGITS.indexOf(Character.toLowerCase(next()));
      if (digit < 0) {
        throw error("Expected a hex digit");
      }
      code = code * HEX_RADIX + digit;
    }
    return (char) code;
  }

  private static boolean isTokenCharacter(final char c) {
    return Character.isLetterOrDigit(c) || c == '-' || c == '+'
        || c == '.';
  }

  private void skipWhitespace() {
    while (!atEnd() && isWhitespace(text.charAt(position))) {
      position++;
    }
  }

  /** JSON whitespace: space, tab, line feed and carriage return only. */
  private static boolean isWhitespace(final char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\r';
  }

  private boolean isNext(final char expected) {
    return !atEnd() && text.charAt(position) == expected;
  }

  /** Steps over the expected character, if it is next. */
  private boolean skip(final char expected) {
    if (isNext(expected)) {
      position++;
      return true;
    }
    return false;
  }

  private void expect(final char expected) throws ParseException {
    if (!skip(expected)) {
      throw error("Expected '" + expected + "'");
    }
  }

  private char next() throws ParseException {
    if (atEnd()) {
      throw error("Unexpected end of the text");
    }
    return text.charAt(position++);
  }

  private boolean atEnd() {
    return position >= text.length();
  }

  private ParseException error(final String problem) {
    return new ParseException(
        problem + " at position " + position + ".", position);
  }
}
