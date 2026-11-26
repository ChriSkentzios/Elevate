package elevators.ui;

/**
 * The floor bounds of the building. Floors are numbered from the ground
 * floor upward, so a building of n levels has floors 0 .. n-1.
 */
public final class BuildingConfiguration {

  /** Smallest number of floors allowed by the specification. */
  public static final int MIN_FLOOR_COUNT = 3;

  /** Largest number of floors allowed by the specification. */
  public static final int MAX_FLOOR_COUNT = 200;

  private final int lowestFloor;

  private final int floorCount;

  /**
   * Creates the floor bounds of a building.
   *
   * @param lowestFloorNumber The ground floor number.
   * @param numberOfFloors How many levels the building has (3..200).
   */
  public BuildingConfiguration(final int lowestFloorNumber,
                               final int numberOfFloors) {
    if (numberOfFloors < MIN_FLOOR_COUNT
            || numberOfFloors > MAX_FLOOR_COUNT) {
      throw new IllegalArgumentException(
          "Floor count must be between " + MIN_FLOOR_COUNT + " and "
          + MAX_FLOOR_COUNT + ", was " + numberOfFloors + ".");
    }
    this.lowestFloor = lowestFloorNumber;
    this.floorCount = numberOfFloors;
  }

  /**
   * Returns the ground floor.
   *
   * @return The lowest floor number.
   */
  public int getLowestFloor() {
    return lowestFloor;
  }

  /**
   * Returns the top floor.
   *
   * @return The top floor number.
   */
  public int getHighestFloor() {
    return lowestFloor + floorCount - 1;
  }

  /**
   * Tells whether a floor is inside the building.
   *
   * @param floor The floor to test.
   * @return True if the floor exists in this building.
   */
  public boolean isValidFloor(final int floor) {
    return floor >= getLowestFloor() && floor <= getHighestFloor();
  }

  /**
   * Rejects a floor that is outside the building.
   *
   * @param floor The floor to check.
   * @throws ElevatorRequestException If the floor is out of bounds.
   */
  public void checkFloor(final int floor) throws ElevatorRequestException {
    if (!isValidFloor(floor)) {
      throw new ElevatorRequestException(
          "Floor " + floor + " is out of range ("
          + getLowestFloor() + " to " + getHighestFloor() + ").");
    }
  }
}
