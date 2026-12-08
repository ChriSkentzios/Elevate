package evaluation.run;

/**
 * The scenario does not fit the building of the central system, e.g. a
 * passenger goes to floor 12 of a building with 10 floors.
 */
public final class ScenarioMismatchException extends Exception {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message What does not fit.
   */
  public ScenarioMismatchException(final String message) {
    super(message);
  }
}
