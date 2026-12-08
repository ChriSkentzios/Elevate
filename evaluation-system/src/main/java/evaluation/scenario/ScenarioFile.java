package evaluation.scenario;

import evaluation.model.PassengerRequest;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Reads a scenario from a CSV file, so that the same passengers can be
 * sent again and shared with other teams.
 *
 * <p>Each line is one passenger: the time in ms from the start of the
 * scenario, the start floor and the destination floor, e.g.
 *
 * <pre>
 * timeMs,startFloor,destinationFloor
 * 0,0,7
 * 2000,5,0
 * </pre>
 *
 * <p>The header line is optional. Empty lines and lines starting with
 * {@code #} are skipped. Lines need not be in time order; the passengers
 * are returned in time order, and those with the same time keep the order
 * of the file. Passengers are named {@code P001}, {@code P002}, and so on,
 * in the order of the file.
 *
 * <p>Whether the floors exist in the building is checked later, against
 * the central system's configuration.
 */
public final class ScenarioFile {

  /** The optional first line. */
  public static final String HEADER = "timeMs,startFloor,destinationFloor";

  private static final int FIELDS = 3;

  private static final String BYTE_ORDER_MARK = "﻿";

  private ScenarioFile() {
  }

  /**
   * Reads a scenario file in UTF-8.
   *
   * @param file The file.
   * @return The passengers, in time order.
   * @throws IOException If the file cannot be read.
   * @throws ScenarioFileException If a line is wrong, or there is no
   *     passenger at all.
   */
  public static List<PassengerRequest> read(final Path file)
      throws IOException, ScenarioFileException {
    try (Reader reader = Files.newBufferedReader(file,
        StandardCharsets.UTF_8)) {
      return read(reader);
    }
  }

  /**
   * Reads a scenario.
   *
   * @param source Where to read it from; it is not closed.
   * @return The passengers, in time order.
   * @throws IOException If reading fails.
   * @throws ScenarioFileException If a line is wrong, or there is no
   *     passenger at all.
   */
  public static List<PassengerRequest> read(final Reader source)
      throws IOException, ScenarioFileException {
    final BufferedReader lines = new BufferedReader(source);
    final List<PassengerRequest> passengers = new ArrayList<>();
    int lineNumber = 0;
    String line;
    while ((line = lines.readLine()) != null) {
      lineNumber++;
      // A spreadsheet program may start the file with a byte order mark.
      final String text = (lineNumber == 1)
          ? line.replace(BYTE_ORDER_MARK, "").strip()
          : line.strip();
      if (text.isEmpty() || text.startsWith("#")
          || (passengers.isEmpty() && text.equalsIgnoreCase(HEADER))) {
        continue;
      }
      passengers.add(parseLine(text, lineNumber, passengers.size() + 1));
    }
    if (passengers.isEmpty()) {
      throw new ScenarioFileException("The scenario has no passengers.");
    }
    passengers.sort(Comparator.comparingLong(
        PassengerRequest::getSubmitTimeMs));
    return passengers;
  }

  private static PassengerRequest parseLine(final String text,
                                            final int lineNumber,
                                            final int passengerNumber)
      throws ScenarioFileException {
    final String[] fields = text.split(",", -1);
    if (fields.length != FIELDS) {
      throw new ScenarioFileException(lineNumber, "expected " + FIELDS
          + " values (" + HEADER + "), got " + fields.length + ": \""
          + text + "\"");
    }
    final long time = number(fields[0], "timeMs", lineNumber);
    final long start = number(fields[1], "startFloor", lineNumber);
    final long destination =
        number(fields[2], "destinationFloor", lineNumber);
    if (start > Integer.MAX_VALUE || destination > Integer.MAX_VALUE) {
      throw new ScenarioFileException(lineNumber, "floor is too large");
    }
    if (start == destination) {
      throw new ScenarioFileException(lineNumber,
          "start and destination floor are both " + start);
    }
    return new PassengerRequest(
        ScenarioGenerator.passengerId(passengerNumber), time,
        (int) start, (int) destination);
  }

  private static long number(final String field, final String name,
                             final int lineNumber)
      throws ScenarioFileException {
    final String value = field.strip();
    final long number;
    try {
      number = Long.parseLong(value);
    } catch (final NumberFormatException e) {
      throw new ScenarioFileException(lineNumber,
          name + " must be a whole number, got \"" + value + "\"");
    }
    if (number < 0) {
      throw new ScenarioFileException(lineNumber,
          name + " cannot be negative, got " + number);
    }
    return number;
  }
}
