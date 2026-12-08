package evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import evaluation.client.CentralClient;
import evaluation.client.CentralClient.BuildingConfig;
import evaluation.client.CentralException;
import evaluation.client.FakeHttpTransport;
import evaluation.client.HttpCentralClient;
import evaluation.output.CsvWriter;
import evaluation.run.FakeCentral;
import evaluation.run.MutableClock;
import evaluation.run.Sleeper;
import evaluation.server.EventLog;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.BindException;
import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs the whole program with a fake central system and fake elevators:
 * no network, no real waiting.
 */
class EvaluationMainTest {

  private static final long EPOCH = 1_765_000_000_000L;

  private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();

  private final ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

  private final PrintStream out =
      new PrintStream(outBytes, true, StandardCharsets.UTF_8);

  private final PrintStream err =
      new PrintStream(errBytes, true, StandardCharsets.UTF_8);

  private final MutableClock clock = new MutableClock(EPOCH);

  /** The environment of a test; the fake central is made with its log. */
  private final class TestEnvironment implements EvaluationMain.Environment {

    private final BuildingConfig building;

    private FakeCentral fake;

    private boolean portTaken;

    private boolean serverStopped;

    private CentralClient central;

    TestEnvironment(final BuildingConfig config) {
      this.building = config;
    }

    @Override
    public CentralClient central(final String baseUrl) {
      return (central != null) ? central : fake;
    }

    @Override
    public AutoCloseable startServer(final int port, final EventLog log)
        throws IOException {
      if (portTaken) {
        throw new BindException("Address already in use: bind");
      }
      fake = new FakeCentral(clock, log, building);
      return () -> serverStopped = true;
    }

    @Override
    public Clock clock() {
      return clock;
    }

    @Override
    public Sleeper sleeper() {
      return duration -> fake.sleep(duration);
    }
  }

  private int run(final TestEnvironment env, final String... args) {
    return EvaluationMain.run(args, out, err, env);
  }

  private String err() {
    return errBytes.toString(StandardCharsets.UTF_8);
  }

  private String out() {
    return outBytes.toString(StandardCharsets.UTF_8);
  }

  @Test
  void fullRunOfAGeneratedScenarioWritesTheResults(@TempDir final Path dir)
      throws Exception {
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));
    final Path base = dir.resolve("run");

    final int code = run(env, "--scenario", "morning", "--passengers", "5",
        "--seed", "7", "--interval", "1000", "--output", base + ".csv",
        "--floors", "10", "--elevators", "2");

    assertEquals(0, code, err());
    assertTrue(env.serverStopped);
    assertTrue(out().contains("Listening for elevator events on port 8070"));
    assertTrue(out().contains("5 sent, 5 accepted, 0 rejected"), out());
    assertTrue(out().contains("5 completed, 0 unfinished"), out());
    final List<String> csv = Files.readAllLines(dir.resolve("run.csv"));
    assertEquals(CsvWriter.HEADER, csv.get(0));
    assertEquals(6, csv.size());
    assertTrue(csv.get(1).startsWith("P001,1,0,"), csv.get(1));
    final String json = Files.readString(dir.resolve("run.json"));
    assertTrue(json.contains("\"completed\": 5,"), json);
    assertTrue(json.contains("\"scenario\": \"morning (seed 7, 5 passengers, "
        + "one every 1000 ms)\""), json);
  }

  @Test
  void fullRunOfAScenarioFile(@TempDir final Path dir) throws Exception {
    final Path file = dir.resolve("my.csv");
    Files.writeString(file, "timeMs,startFloor,destinationFloor\n"
        + "0,0,2\n1500,2,0\n");
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(3, 2));

    final int code = run(env, "--scenario", file.toString(), "--output",
        dir.resolve("out").toString());

    assertEquals(0, code, err());
    assertTrue(out().contains("Scenario my.csv: 2 sent"), out());
    assertTrue(Files.exists(dir.resolve("out.csv")));
    assertTrue(Files.exists(dir.resolve("out.json")));
  }

  @Test
  void wrongArgumentsGiveExitCode2() {
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));

    assertEquals(2, run(env, "--speed", "10"));
    assertTrue(err().contains("Unknown argument: --speed"), err());
    assertTrue(err().contains("Usage: evaluation-system"), err());
    assertEquals(2, run(env, "--port", "0"));
    assertEquals(2, run(env, "--passengers", "many"));
    assertEquals(2, run(env, "--timeout"));
    assertEquals(2, run(env, "--central", "localhost:8080"));
    assertEquals(2, run(env, "--floors", "201"));
  }

  @Test
  void wrongScenarioFileGivesExitCode2(@TempDir final Path dir)
      throws Exception {
    final Path file = dir.resolve("bad.csv");
    Files.writeString(file, "0,0,2\n1000,3,3\n");
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));

    assertEquals(2, run(env, "--scenario", file.toString()));
    assertTrue(err().contains("Scenario file " + file
        + ": Line 2: start and destination floor are both 3"), err());

    assertEquals(2, run(env, "--scenario", dir.resolve("none.csv")
        .toString()));
    assertTrue(err().contains("is not morning, evening, random or a "
        + "readable file"), err());

    assertEquals(2, run(env, "--scenario", file.toString(), "--seed", "1"));
    assertTrue(err().contains("not for a scenario file"), err());
  }

  @Test
  void scenarioThatDoesNotFitGivesExitCode2(@TempDir final Path dir)
      throws Exception {
    final Path file = dir.resolve("high.csv");
    Files.writeString(file, "0,0,15\n");
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));

    assertEquals(2, run(env, "--scenario", file.toString()));
    assertTrue(err().contains("uses floor 15"), err());
  }

  @Test
  void buildingOtherThanExpectedGivesExitCode2() {
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));

    assertEquals(2, run(env, "--elevators", "4"));
    assertTrue(err().contains("--elevators is 4, but the central system "
        + "has 2 elevators."), err());
  }

  @Test
  void portTakenGivesExitCode1() {
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));
    env.portTaken = true;

    assertEquals(1, run(env, "--port", "8090"));
    assertTrue(err().contains("cannot listen on port 8090"), err());
  }

  @Test
  void centralSystemDownGivesExitCode1() {
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));
    env.central = new HttpCentralClient("http://localhost:8080",
        new FakeHttpTransport().fail(new ConnectException("refused")));

    assertEquals(1, run(env));
    assertTrue(err().contains("did not answer GET /config"), err());
    assertTrue(env.serverStopped);
  }

  @Test
  void failedResetGivesExitCode1() {
    final TestEnvironment env = new TestEnvironment(new BuildingConfig(10, 2));
    env.central = new FailingResetCentral();

    assertEquals(1, run(env));
    assertTrue(err().contains("Elevators not reset: B"), err());
  }

  @Test
  void defaultOutputIsInTheResultsFolder() {
    final EvaluationOptions options =
        EvaluationOptions.parse(new String[] {"--scenario", "evening"});

    // EPOCH is 2025-12-06 05:46:40 UTC.
    assertEquals("results/evening-20251206-054640",
        EvaluationMain.outputBase(options, clock));
  }

  /** A central system whose reset fails. */
  private static final class FailingResetCentral implements CentralClient {

    @Override
    public BuildingConfig config() {
      return new BuildingConfig(10, 2);
    }

    @Override
    public void reset() throws CentralException {
      throw new CentralException("POST /reset answered 503: "
          + "Elevators not reset: B");
    }

    @Override
    public SubmitResult submit(final int startFloor,
                               final int destinationFloor) {
      throw new AssertionError("No request after a failed reset.");
    }

    @Override
    public List<RequestState> requests() {
      throw new AssertionError("No request after a failed reset.");
    }
  }
}
