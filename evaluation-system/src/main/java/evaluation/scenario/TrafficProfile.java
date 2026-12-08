package evaluation.scenario;

import java.util.Locale;

/**
 * Where the passengers of a generated scenario come from and go to.
 */
public enum TrafficProfile {

  /** Morning peak: everyone starts at the ground floor and goes up. */
  MORNING,

  /** Evening peak: everyone goes down to the ground floor. */
  EVENING,

  /** Random trips between any two different floors. */
  RANDOM;

  /**
   * The name used on the command line, e.g. {@code morning}.
   *
   * @return The lower-case name.
   */
  public String cliName() {
    return name().toLowerCase(Locale.ROOT);
  }

  /**
   * Finds the profile with the given command-line name.
   *
   * @param name E.g. {@code morning}; case is ignored.
   * @return The profile, or null if there is none with that name.
   */
  public static TrafficProfile fromCliName(final String name) {
    for (final TrafficProfile profile : values()) {
      if (profile.cliName().equalsIgnoreCase(name)) {
        return profile;
      }
    }
    return null;
  }
}
