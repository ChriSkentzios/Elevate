package elevators.ui;

/**
 * Where a request for an elevator stands.
 */
public enum AssignmentStatus {

  /** An elevator has been assigned; the user can be told which one. */
  ASSIGNED,

  /** No elevator is free yet; ask again later with the request code. */
  WAITING
}
