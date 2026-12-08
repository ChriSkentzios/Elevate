package evaluation.model;

/**
 * One event of an elevator, as it arrived at {@code POST /events}
 * (section 6 of docs/rest-api.md).
 *
 * @param elevator The elevator's letter, e.g. {@code A}.
 * @param type What happened.
 * @param requestId The request the event is about; null for
 *     {@link Type#IDLE}.
 * @param floor The floor where it happened.
 * @param timeMs When it happened, in ms since 1970 by the elevator's
 *     clock ({@code System.currentTimeMillis()}).
 */
public record ElevatorEventRecord(String elevator, Type type,
                                  String requestId, int floor,
                                  long timeMs) {

  /** The kinds of event the contract has. */
  public enum Type {

    /** The passenger got in. */
    PICKED_UP,

    /** The passenger got out at the destination. */
    DROPPED_OFF,

    /** The elevator finished all its stops. */
    IDLE;

    /**
     * Finds the type with the given name.
     *
     * @param name E.g. {@code PICKED_UP}; case matters, as in the
     *     contract.
     * @return The type, or null if there is none with that name.
     */
    public static Type fromName(final String name) {
      for (final Type type : values()) {
        if (type.name().equals(name)) {
          return type;
        }
      }
      return null;
    }
  }
}
