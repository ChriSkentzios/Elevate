package evaluation.output;

import evaluation.model.PassengerResult;
import evaluation.run.RunResult;
import java.io.IOException;
import java.io.Writer;

/**
 * Writes one line per passenger of a run, for the technical report or a
 * spreadsheet. Times are in ms from the start of the scenario; a time that
 * never came is left empty, never written as 0.
 *
 * <pre>
 * passenger,requestId,startFloor,destinationFloor,httpStatus,elevator,
 *   createdMs,assignedMs,pickedUpMs,droppedOffMs,waitMs,travelMs,totalMs
 * P001,1,0,7,200,A,0,12,6230,19840,6230,13610,19840
 * </pre>
 */
public final class CsvWriter {

  /** The first line. */
  public static final String HEADER = "passenger,requestId,startFloor,"
      + "destinationFloor,httpStatus,elevator,createdMs,assignedMs,"
      + "pickedUpMs,droppedOffMs,waitMs,travelMs,totalMs";

  private CsvWriter() {
  }

  /**
   * Writes the passengers of a run.
   *
   * @param run The run.
   * @param out Where to write; it is not closed.
   * @throws IOException If writing fails.
   */
  public static void write(final RunResult run, final Writer out)
      throws IOException {
    out.write(HEADER);
    out.write('\n');
    for (final PassengerResult p : run.passengers()) {
      out.write(line(p));
      out.write('\n');
    }
    out.flush();
  }

  /**
   * One passenger's line, without the line end.
   *
   * @param p The passenger's result.
   * @return The line.
   */
  static String line(final PassengerResult p) {
    return String.join(",",
        p.passenger().getRequestId(),
        text(p.requestId()),
        String.valueOf(p.passenger().getStartFloor()),
        String.valueOf(p.passenger().getDestinationFloor()),
        String.valueOf(p.httpStatus()),
        text(p.elevator()),
        String.valueOf(p.createdMs()),
        number(p.assignedMs()),
        number(p.pickedUpMs()),
        number(p.droppedOffMs()),
        number(p.waitingMs()),
        number(p.travelMs()),
        number(p.totalMs()));
  }

  private static String text(final String value) {
    return (value == null) ? "" : value;
  }

  private static String number(final Number value) {
    return (value == null) ? "" : String.valueOf(value.longValue());
  }
}
