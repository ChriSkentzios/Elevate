package elevators.ui;

/**
 * A request for an elevator: where the user is and where they want to go.
 * Built only through {@link #of}, so every instance is already validated.
 */
public final class AssignmentRequest {

  private final int originFloor;

  private final int destinationFloor;

  private AssignmentRequest(final int origin, final int destination) {
    this.originFloor = origin;
    this.destinationFloor = destination;
  }

  /**
   * Creates a request after checking both floors.
   *
   * @param origin The floor the request is made from.
   * @param destination The floor the user wants to reach.
   * @param building The floor bounds to validate against.
   * @return A validated request.
   * @throws ElevatorRequestException If a floor is out of bounds or the
   *     two floors are the same.
   */
  public static AssignmentRequest of(final int origin,
                                     final int destination,
                                     final BuildingConfiguration building)
          throws ElevatorRequestException {
    building.checkFloor(origin);
    building.checkFloor(destination);
    if (origin == destination) {
      throw new ElevatorRequestException(
          "You are already on floor " + destination + ".");
    }
    return new AssignmentRequest(origin, destination);
  }

  /**
   * Returns where the user is.
   *
   * @return The floor the request was made from.
   */
  public int getOriginFloor() {
    return originFloor;
  }

  /**
   * Returns where the user wants to go.
   *
   * @return The floor the user wants to reach.
   */
  public int getDestinationFloor() {
    return destinationFloor;
  }

  @Override
  public String toString() {
    return "AssignmentRequest{from=" + originFloor
        + ", to=" + destinationFloor + "}";
  }
}
