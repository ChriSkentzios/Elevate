# Elevator User Interface (Άτομο 7)

Command-line user interface for the destination-dispatch elevator system
(Programming II team project).

The user, standing at an installation floor, enters a destination floor and
the interface shows the identifier letter of the elevator assigned to them
(e.g. `A`, `B`) or a clear error message.

## Status

Start-up skeleton. The REST contract between this interface and the central
control system is **still being agreed**, so assignments currently come from
a simulated service (`MockAssignmentService`). The console talks only to the
`AssignmentService` interface, so a `RestAssignmentService` can be dropped in
later with no change to the interface code.

## Requirements

- JDK 21+
- Maven 3.9+

## Build and test

```
mvn package
```

This compiles the code and runs the JUnit 5 tests.

The tests use only in-memory streams: no console, network or timing. The
whole program is tested through `Main.run`, which takes the arguments and
the input, output and error streams and returns the exit code; `main` only
passes it the standard streams and ends the process with that code.

The console waits through a `Sleeper` it is given, like the streams. The
program gives it a `ThreadSleeper` (`Thread.sleep`); the tests give it a
`RecordingSleeper` that returns at once and records each pause, so the
waiting cases run without waiting.

## Quality tools

```
mvn verify
```

This runs the tests and then the three quality tools:

| Tool       | What it does                              | Report                                   | Fails the build?        |
|------------|-------------------------------------------|------------------------------------------|-------------------------|
| JaCoCo     | Measures which code the tests execute     | `target/site/jacoco/index.html`          | No                      |
| SpotBugs   | Looks for likely bugs in the compiled code | `target/reports/spotbugs.html`, `target/spotbugsXml.xml` | Yes, on any finding |
| Checkstyle | Compares the code with Google Java Style  | `target/checkstyle-result.xml`           | No (report only)        |

Checkstyle prints only the number of violations. For a readable HTML list
run `mvn checkstyle:checkstyle` and open `target/reports/checkstyle.html`.

One SpotBugs finding is excluded, in `spotbugs-exclude.xml`:
`EI_EXPOSE_REP2` on the `output` field of `ConsoleUserInterface`. The class
keeps the `PrintStream` it is given. That is intended: the caller supplies
the streams so that the dialogue can be tested with in-memory streams, and a
stream cannot be defensively copied. The exclusion covers only that class,
field and bug pattern; any other finding still fails the build.

The JaCoCo agent is attached with paths relative to the project directory
(see the comment in `pom.xml`), so coverage also works when the project is
under a folder whose name has non-ASCII characters.

## Run

```
mvn exec:java -Dexec.args="--floor 0 --floors 3 --elevators 2"
```

or, after `mvn package`:

```
java -jar target/elevator-ui-0.1.0.jar --floor 0 --floors 3 --elevators 2
```

### Arguments

| Argument       | Meaning                                   | Default     |
|----------------|-------------------------------------------|-------------|
| `--floor N`    | Installation floor                        | 0           |
| `--floors C`   | Number of floor levels, ground 0 included (3–200) | 3 (floors 0–2) |
| `--elevators K`| Number of elevators (2–20)                | 2           |
| `--host H`     | Central-system host (reserved for REST)   | localhost   |
| `--port P`     | Central-system port, 1–65535 (reserved for REST) | 8080 |

Floors are numbered from `0` (ground floor) upward.

## Example session

```
Elevator interface - floor 0 (floors 0 to 2).
Enter your destination floor, or "quit" to exit.
Destination floor> 2
  Take elevator A.
Destination floor> abc
  "abc" is not a floor number. Please type a whole number.
Destination floor> 9
  Floor 9 is out of range (0 to 2).
Destination floor> 0
  You are already on floor 0.
Destination floor> quit
Goodbye.
```

## Design

| Class / type            | Responsibility                                           |
|-------------------------|----------------------------------------------------------|
| `Main`                  | Parse command-line arguments, wire objects, run the loop |
| `ConsoleUserInterface`  | The text dialogue: prompt, parse, request, show result   |
| `AssignmentService`     | Interface: `requestElevator(request) -> result`, `checkStatus(code) -> result` |
| `AssignmentResult`      | Request code, status and, once assigned, elevator letter |
| `AssignmentStatus`      | `ASSIGNED` or `WAITING`                                  |
| `MockAssignmentService` | Simulated assignment (round-robin A, B, …), codes R-000001, R-000002, …; can be set to keep requests waiting for a fixed number of status checks, or to fail one request or status check |
| `Sleeper`               | Interface: pause for a given time (lets the tests skip the waiting) |
| `ThreadSleeper`         | The real `Sleeper`, with `Thread.sleep`                  |
| `AssignmentRequest`     | Validated origin + destination floors                    |
| `BuildingConfiguration` | Floor bounds; validates floors                           |
| `ElevatorRequestException` | A request could not be served (shown to the user)     |
| `ServiceUnavailableException` | The service could not be reached or did not answer; carries the cause (not shown to the user) |

### Waiting for an elevator

If no elevator is free, the service answers the request as waiting, with
a request code. The console then shows a wait message and, without
reading new input, checks the status of that request every 2 seconds
(`STATUS_CHECK_INTERVAL`) for as long as it takes. When an elevator is
assigned it shows it as usual and goes on to the next user. The request
code is used only between the console and the service and is never shown
to the user.

The console never gives up on a waiting request by itself. The request
stays queued in the central system, and if the console left it there,
an elevator could later be assigned to a user who has gone. Whether and
when a request is cancelled is for the central system to decide, as part
of the REST contract.

The simulated service used by the program assigns every request at once,
so the program never waits. The waiting is switched on only in the tests,
with `new MockAssignmentService(elevators, statusChecksUntilAssigned)`.

### When the service does not answer

A service that cannot reach the central system throws a
`ServiceUnavailableException`, with the underlying failure as its cause.
The console then shows "The elevator system is not responding. Please try
again." and goes on with the dialogue, whether the failure came with the
request or with a status check while the user was waiting. The exit code
does not change. The technical message and cause are not shown to the
user.

Refusals the user can act on (e.g. a floor out of range) stay plain
`ElevatorRequestException`s, and their message is shown as it is.

The simulated service used by the program never fails. In the tests it is
set up to fail one call with `failOnRequest(n)` or `failOnStatusCheck(n)`.

### Next step (when the REST contract is agreed)

Add `RestAssignmentService implements AssignmentService` that submits the
request over HTTP to the central control system and returns its result,
and asks the status of a waiting request by its code. Replace the one line
in `Main` that constructs `MockAssignmentService` (marked with a `TODO`).
Nothing else changes.

## Handled cases

- Valid destination -> assigned elevator letter
- No elevator free -> "Please wait" message, status checked every 2 s
  until an elevator is assigned, then the assigned elevator letter
- Non-numeric input -> hint, loop continues
- Floor out of range -> range message, loop continues
- Origin == destination -> "already on floor N" message
- Service does not answer, on request or while waiting -> "not
  responding, please try again" message, loop continues
- Bad argument, or a value outside its limits -> error + usage, exit code 2
