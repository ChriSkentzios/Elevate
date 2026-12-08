package evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import evaluation.scenario.TrafficProfile;
import org.junit.jupiter.api.Test;

class EvaluationOptionsTest {

  private static EvaluationOptions parse(final String... args) {
    return EvaluationOptions.parse(args);
  }

  private static String error(final String... args) {
    return assertThrows(IllegalArgumentException.class, () -> parse(args))
        .getMessage();
  }

  @Test
  void defaults() {
    final EvaluationOptions o = parse();

    assertEquals("http://localhost:8080", o.central());
    assertEquals(8070, o.port());
    assertEquals(TrafficProfile.RANDOM, o.profile());
    assertNull(o.scenarioFile());
    assertEquals(20, o.passengers());
    assertEquals(2000, o.intervalMs());
    assertEquals(42, o.seed());
    assertEquals(600, o.timeoutSeconds());
    assertNull(o.output());
    assertNull(o.floors());
    assertNull(o.elevators());
  }

  @Test
  void everyOption() {
    final EvaluationOptions o = parse("--central", "http://10.0.0.5:9000/",
        "--port", "8090", "--scenario", "MORNING", "--passengers", "100",
        "--interval", "0", "--seed", "-3", "--timeout", "30",
        "--output", "results/x", "--floors", "20", "--elevators", "4");

    assertEquals("http://10.0.0.5:9000", o.central());
    assertEquals(8090, o.port());
    assertEquals(TrafficProfile.MORNING, o.profile());
    assertEquals(100, o.passengers());
    assertEquals(0, o.intervalMs());
    assertEquals(-3, o.seed());
    assertEquals(30, o.timeoutSeconds());
    assertEquals("results/x", o.output());
    assertEquals(20, o.floors());
    assertEquals(4, o.elevators());
  }

  @Test
  void otherScenarioIsAFile() {
    final EvaluationOptions o = parse("--scenario", "peak.csv");

    assertNull(o.profile());
    assertEquals("peak.csv", o.scenarioFile());
  }

  @Test
  void wrongValuesNameTheOption() {
    assertEquals("Unknown argument: --speed", error("--speed", "2"));
    assertEquals("Missing value after --seed.", error("--seed"));
    assertEquals("--port must be between 1 and 65535, got 70000.",
        error("--port", "70000"));
    assertEquals("--passengers expects a whole number, got \"ten\".",
        error("--passengers", "ten"));
    assertEquals("--passengers must be between 1 and 1000, got 0.",
        error("--passengers", "0"));
    assertEquals("--timeout must be between 1 and 86400, got 0.",
        error("--timeout", "0"));
    assertEquals("--elevators must be between 2 and 20, got 1.",
        error("--elevators", "1"));
    assertEquals("--floors must be between 3 and 200, got 2.",
        error("--floors", "2"));
    assertEquals("--scenario needs a value.", error("--scenario", " "));
    assertEquals("Expected an address like http://localhost:8080, got "
        + "\"8080\".", error("--central", "8080"));
  }

  @Test
  void generatorOptionsAreNotForAFile() {
    assertEquals("--passengers, --interval and --seed are for morning, "
        + "evening and random, not for a scenario file.",
        error("--scenario", "x.csv", "--passengers", "3"));
  }
}
