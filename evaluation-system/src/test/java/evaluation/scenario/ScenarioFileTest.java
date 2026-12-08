package evaluation.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import evaluation.model.PassengerRequest;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScenarioFileTest {

  private static List<PassengerRequest> read(final String text)
      throws IOException, ScenarioFileException {
    return ScenarioFile.read(new StringReader(text));
  }

  private static String error(final String text) {
    return assertThrows(ScenarioFileException.class, () -> read(text))
        .getMessage();
  }

  @Test
  void readsPassengersWithHeaderAndComments() throws Exception {
    final List<PassengerRequest> list = read(
        "timeMs,startFloor,destinationFloor\n"
        + "# morning, two passengers\n"
        + "0,0,7\n"
        + "\n"
        + " 2000 , 5 , 0 \n");

    assertEquals(2, list.size());
    assertEquals("P001", list.get(0).getRequestId());
    assertEquals(0, list.get(0).getSubmitTimeMs());
    assertEquals(7, list.get(0).getDestinationFloor());
    assertEquals("P002", list.get(1).getRequestId());
    assertEquals(2000, list.get(1).getSubmitTimeMs());
    assertEquals(5, list.get(1).getStartFloor());
    assertEquals(0, list.get(1).getDestinationFloor());
  }

  @Test
  void headerIsOptionalAndLinesAreSortedByTime() throws Exception {
    final List<PassengerRequest> list = read("3000,1,2\n0,2,1\n3000,0,2\n");

    assertEquals(List.of("P002", "P001", "P003"), List.of(
        list.get(0).getRequestId(), list.get(1).getRequestId(),
        list.get(2).getRequestId()));
  }

  @Test
  void readsFileWithByteOrderMarkAndWindowsLineEnds(@TempDir final Path dir)
      throws Exception {
    final Path file = dir.resolve("scenario.csv");
    Files.writeString(file,
        "﻿timeMs,startFloor,destinationFloor\r\n0,0,3\r\n",
        StandardCharsets.UTF_8);

    final List<PassengerRequest> list = ScenarioFile.read(file);

    assertEquals(1, list.size());
    assertEquals(3, list.get(0).getDestinationFloor());
  }

  @Test
  void wrongNumberOfValuesNamesTheLine() {
    assertEquals("Line 3: expected 3 values "
        + "(timeMs,startFloor,destinationFloor), got 2: \"1000,4\"",
        error("timeMs,startFloor,destinationFloor\n0,0,1\n1000,4\n"));
  }

  @Test
  void textInsteadOfNumberNamesTheField() {
    assertEquals("Line 2: startFloor must be a whole number, got \"two\"",
        error("0,0,1\n500,two,3\n"));
  }

  @Test
  void negativeValuesAreRejected() {
    assertEquals("Line 1: timeMs cannot be negative, got -5",
        error("-5,0,1\n"));
    assertEquals("Line 1: destinationFloor cannot be negative, got -1",
        error("0,0,-1\n"));
  }

  @Test
  void sameStartAndDestinationIsRejected() {
    assertEquals("Line 1: start and destination floor are both 4",
        error("0,4,4\n"));
  }

  @Test
  void hugeFloorIsRejected() {
    assertEquals("Line 1: floor is too large", error("0,0,99999999999\n"));
  }

  @Test
  void fileWithoutPassengersIsRejected() {
    final ScenarioFileException e = assertThrows(
        ScenarioFileException.class,
        () -> read("timeMs,startFloor,destinationFloor\n# nothing\n"));

    assertEquals("The scenario has no passengers.", e.getMessage());
    assertEquals(0, e.getLine());
  }

  @Test
  void missingFileIsAnIoError(@TempDir final Path dir) {
    assertThrows(IOException.class,
        () -> ScenarioFile.read(dir.resolve("missing.csv")));
  }
}
