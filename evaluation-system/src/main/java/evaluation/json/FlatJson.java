package evaluation.json;

import java.math.BigDecimal;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Reads and writes the small JSON texts of the REST contract, so that no
 * JSON library is needed.
 *
 * <p>It reads a flat object, whose values are strings, numbers,
 * {@code true}, {@code false} or {@code null}, and an array of such
 * objects, as in {@code GET /requests}. A nested object or array inside an
 * object is rejected, because none of the agreed messages has one. In the
 * returned map a string is a {@link String}, a number a {@link BigDecimal},
 * {@code true} and {@code false} a {@link Boolean}, and {@code null} a null
 * value.
 *
 * <p>The reading part is the {@code FlatJsonParser} of elevator-ui, with
 * arrays added; the modules are built apart, so they cannot share it.
 */
public final class FlatJson {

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

  private FlatJson(final String json) {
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
  public static Map<String, Object> parseObject(final String json)
      throws ParseException {
    final FlatJson parser = new FlatJson(json);
    final Map<String, Object> members = parser.readObject();
    parser.expectEnd();
    return members;
  }

  /**
   * Reads a JSON text that holds an array of flat objects.
   *
   * @param json The JSON text, e.g. {@code [{"a": 1}, {"a": 2}]}.
   * @return The objects in order; read-only.
   * @throws ParseException If the text is not such an array.
   */
  public static List<Map<String, Object>> parseObjectArray(final String json)
      throws ParseException {
    final FlatJson parser = new FlatJson(json);
    final List<Map<String, Object>> objects = new ArrayList<>();
    parser.skipWhitespace();
    parser.expect('[');
    parser.skipWhitespace();
    if (!parser.skip(']')) {
      do {
        objects.add(parser.readObject());
        parser.skipWhitespace();
      } while (parser.skip(','));
      parser.expect(']');
    }
    parser.expectEnd();
    return Collections.unmodifiableList(objects);
  }

  /**
   * Writes a text as a JSON string, with quotes and escapes.
   *
   * @param value The text, or null.
   * @return E.g. {@code "a \"b\""}, or {@code null} for a null text.
   */
  public static String quote(final String value) {
    if (value == null) {
      return "null";
    }
    final StringBuilder out = new StringBuilder(value.length() + 2);
    out.append('"');
    for (int i = 0; i < value.length(); i++) {
      final char c = value.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < FIRST_PLAIN_CHARACTER) {
            out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    return out.append('"').toString();
  }

  private Map<String, Object> readObject() throws ParseException {
    skipWhitespace();
    expect('{');
    final Map<String, Object> members = new LinkedHashMap<>();
    skipWhitespace();
    if (skip('}')) {
      return Collections.unmodifiableMap(members);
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
    return Collections.unmodifiableMap(members);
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

  private void expectEnd() throws ParseException {
    skipWhitespace();
    if (!atEnd()) {
      throw error("Unexpected text after the end");
    }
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
