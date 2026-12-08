package evaluation.scenario;

/**
 * A scenario file that cannot be used: a line that is not three whole
 * numbers, a negative time or floor, or the same start and destination.
 * The message names the file's line and what is wrong with it.
 */
public final class ScenarioFileException extends Exception {

  private static final long serialVersionUID = 1L;

  /** The line of the file with the problem, counting from 1. */
  private final int line;

  /**
   * Creates the exception.
   *
   * @param lineNumber The line with the problem, counting from 1.
   * @param problem What is wrong with it.
   */
  public ScenarioFileException(final int lineNumber, final String problem) {
    super("Line " + lineNumber + ": " + problem);
    this.line = lineNumber;
  }

  /**
   * Creates the exception for a problem with the whole file rather than
   * one line, e.g. that it has no passengers.
   *
   * @param problem What is wrong with the file.
   */
  public ScenarioFileException(final String problem) {
    super(problem);
    this.line = 0;
  }

  /**
   * The line of the file with the problem.
   *
   * @return Its number, counting from 1, or 0 if the problem is with the
   *     whole file.
   */
  public int getLine() {
    return line;
  }
}
