# Elevator User Interface (Άτομο 7)

User interface for the destination-dispatch elevator system
(Programming II team project), in the console or, with `--gui`, in a
window (Swing, part of Java SE; no other library).

The user, standing at an installation floor, enters a destination floor and
the interface shows the identifier letter of the elevator assigned to them
(e.g. `A`, `B`) or a clear error message.

## Status

Assignments come from the central control system over REST
(`RestAssignmentService`). The REST contract (see [below](#rest-contract))
follows the team's REST interface and the central system's draft server,
but the client has **not yet been tried against that server**, which is
still unfinished. Until it runs, start the interface with `--mock` to use
the simulated service (`MockAssignmentService`).

The console and the window talk only to the `AssignmentService`
interface and know nothing about HTTP: only `Main` chooses which service
they get. So both work with `--mock` and with the central system, and a
change of the REST contract changes neither.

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

The REST client makes its HTTP calls through the `HttpTransport`
interface. The program gives it a `JdkHttpTransport` (the JDK's
`HttpClient`); the tests give it a `FakeHttpTransport` that returns
prepared answers (assigned, waiting, 400, 404, 500, timeout, broken JSON,
...) and records each call, and fails the test on any call it was not
prepared for. `Main.run` has a second form that takes the transport, so
the program is also tested without `--mock` and without a network.

The console waits through a `Sleeper` it is given, like the streams. The
program gives it a `ThreadSleeper` (`Thread.sleep`); the tests give it a
`RecordingSleeper` that returns at once and records each pause, so the
waiting cases run without waiting.

The window is tested the same way, without a screen (see
[The window](#the-window---gui)). Its whole behaviour is in
`DestinationScreen`, which has no Swing in it and is driven by a
`ManualBackgroundCaller` (keeps each call to the service until the test
runs it) and a `ManualScheduler` (a clock that moves only when the test
moves it). The contents of the window, `DestinationPanel`, are only
components, which can be made without a screen: the tests build the panel
in a plain container, type in its field, click its buttons and read its
labels.
`Main.run` has a third form that takes the launcher of the window, so
`--gui` is tested with one that only records what it was asked to open.

The tests run with `-Djava.awt.headless=true` (see `pom.xml`), so they
behave the same on a developer's machine as on GitHub Actions, which has
no screen, and cannot open a window by mistake.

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

Not covered by the unit tests, on purpose:

- `JdkHttpTransport`, the thin class that makes the real HTTP calls (a
  unit test of it would need a network or a server), the one line of
  `Main.run` that hands it to the program, and `Main.main`, which ends the
  process.
- `SwingUserInterface`, which only makes the window (`JFrame`), puts the
  tested `DestinationPanel` in it, passes it the keyboard and shows the
  Yes/No question of Exit. A window or a question cannot be shown
  without a screen, and the tests have none. That the Exit button is
  there, asks to close the program and works while the input is off is
  tested in `DestinationPanelTest`.
- `SwingTimerScheduler`, a few lines around a `javax.swing.Timer`: a test
  of it would have to wait for real time to pass, which the tests never
  do.

These were checked by hand (see [Checked by hand](#checked-by-hand)).

## Run

Against the central control system (it must be running, by default on
`localhost:8080`):

```
mvn exec:java -Dexec.args="--floor 0 --floors 3 --host localhost --port 8080"
```

or, after `mvn package`:

```
java -jar target/elevator-ui-0.1.0.jar --floor 0 --floors 3 --host localhost --port 8080
```

If the central system is not running or does not answer, every request
shows "The elevator system is not responding. Please try again." and the
dialogue goes on. The console never hangs: the connection must be made
within 2 seconds and the answer must arrive within 5 seconds
(`JdkHttpTransport.CONNECT_TIMEOUT` and `RESPONSE_TIMEOUT`).

Without the central system, with the simulated service:

```
java -jar target/elevator-ui-0.1.0.jar --floor 0 --floors 3 --elevators 2 --mock
```

In a window instead of the console: the same arguments, plus `--gui`.

```
java -jar target/elevator-ui-0.1.0.jar --gui --mock --floor 0 --floors 200
java -jar target/elevator-ui-0.1.0.jar --gui --host localhost --port 8080
```

or `mvn exec:java -Dexec.args="--gui --mock"`. The program goes on until
the window is closed. On a machine without a screen, `--gui` prints
"Error: --gui needs a screen, and none is available." and ends with exit
code 1.

### Arguments

| Argument       | Meaning                                   | Default     |
|----------------|-------------------------------------------|-------------|
| `--floor N`    | Installation floor                        | 0           |
| `--floors C`   | Number of floor levels, ground 0 included (3–200) | 3 (floors 0–2) |
| `--host H`     | Central-system host name or IP address    | localhost   |
| `--port P`     | Central-system port, 1–65535              | 8080        |
| `--mock`       | Use the simulated service instead of the central system; `--host` and `--port` are then not used | off |
| `--elevators K`| Number of elevators (2–20); used only with `--mock`, since the central system knows its own elevators | 2 |
| `--gui`        | Show the interface in a window instead of the console; the console input is then not read | off |

Floors are numbered from `0` (ground floor) upward.

A host that is not a host name or IP address (e.g. `a/b`, which would
change the address) is an argument error: error message, usage, exit
code 2.

## REST contract

The paths and the field names are those of the team's REST interface and
of the central system's draft server (`CentralCostRestServer.java`). A
change to them must be made in both. Every value below is a constant at
the top of `RestAssignmentService`, so on the client's side a change is
made in that one place.

Bodies are JSON in UTF-8. Default port 8080.

**Request an elevator** — `POST /requests`

```
request:  {"startFloor": 0, "destinationFloor": 2}
200:      {"requestId": "R-000001", "status": "ASSIGNED", "elevator": "A"}
     or   {"requestId": "R-000002", "status": "WAITING",  "elevator": null}
400:      {"error": "<reason>"}          (e.g. a floor that does not exist)
```

`requestId` is text (`"R-000001"`) or a non-negative integer (`1`). An
integer is kept as its digits, so `1` becomes the code `"1"`, and a
status check for it asks `GET /requests/1`. A number with a fraction
or an exponent (`1.5`, `1.0`, `1e3`) is not a request code, even when its
value is whole.

**Status of a request** — `GET /requests/{id}`

```
200:      same body as above
404:      unknown request id
```

How the client treats each answer:

| Answer | Result in the console |
|--------|-----------------------|
| 200, `ASSIGNED` with an elevator letter | "Take elevator X." |
| 200, `WAITING` (`elevator` null or absent) | wait message, status checked every 2 s |
| 400 on a request, with `error` | the central system's `error` text, as it is |
| 400 on a request, without a readable `error` | "The elevator system refused this request." |
| 404 on a status check | "The elevator system does not know this request." |
| no connection, time limit, any other status (404 on a request, 5xx, ...), or a body that cannot be read | "The elevator system is not responding. Please try again." |

"Cannot be read" covers broken JSON, a `requestId` that is missing or is
neither text nor a non-negative integer, a missing or non-string
`status`, an unknown status, `ASSIGNED` without an elevator, and a
status answer about another request id. A 400 is always a refusal, even
without a readable reason, because trying again would not help. Fields the
client does not know are ignored. The request id is percent-encoded in the
path. The JSON is read by a small parser of our own (`FlatJsonParser`),
which accepts a flat object only, so the program needs no library.

Note: the draft server in `CentralCostRestServer.java` (central system,
work in progress) uses the same path and floor fields, and answers with
the same fields and statuses as above, with a numeric `requestId`, which
the client accepts. It does not compile yet, so the two have not been
tried together. It also takes floor 1 and floor 3 when `startFloor` or
`destinationFloor` is missing, instead of answering 400: a mistake in a
field name would then go unnoticed.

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
| `Main`                  | Parse command-line arguments, choose the service (REST, or simulated with `--mock`), wire objects, run the loop |
| `ConsoleUserInterface`  | The text dialogue: prompt, parse, request, show result   |
| `AssignmentService`     | Interface: `requestElevator(request) -> result`, `checkStatus(code) -> result` |
| `AssignmentResult`      | Request code, status and, once assigned, elevator letter |
| `AssignmentStatus`      | `ASSIGNED` or `WAITING`                                  |
| `RestAssignmentService` | The real service: asks the central system over REST; holds the whole REST contract and maps its answers and failures to results and exceptions |
| `HttpTransport`         | Interface: send one GET or POST, return status code and body (lets the tests skip the network) |
| `JdkHttpTransport`      | The real `HttpTransport`, with the JDK's `HttpClient` and time limits |
| `FlatJsonParser`        | Reads a flat JSON object (strings, numbers, booleans, null) |
| `MockAssignmentService` | Simulated assignment (round-robin A, B, …), codes R-000001, R-000002, …; can be set to keep requests waiting for a fixed number of status checks, or to fail one request or status check |
| `Sleeper`               | Interface: pause for a given time (lets the tests skip the waiting) |
| `ThreadSleeper`         | The real `Sleeper`, with `Thread.sleep`                  |
| `AssignmentRequest`     | Validated origin + destination floors                    |
| `BuildingConfiguration` | Floor bounds; validates floors                           |
| `ElevatorRequestException` | A request could not be served (shown to the user)     |
| `ServiceUnavailableException` | The service could not be reached or did not answer; carries the cause (not shown to the user) |
| `DestinationScreen`     | What the window shows and does, without Swing: typed entry, checks, request, waiting, messages, clearing for the next user |
| `DestinationPanel`      | The contents of the window (Swing components, no window): instruction, entry field, Go, labels and Exit button; passes what is typed to `DestinationScreen`, redraws from it |
| `SwingUserInterface`    | The window: puts a `DestinationPanel` in a `JFrame`, passes it the keyboard, asks Yes/No before Exit closes the program |
| `BackgroundCaller`      | Interface: make a call to the service on another thread and hand its outcome back (lets the tests run each call by hand) |
| `SwingWorkerCaller`     | The real `BackgroundCaller`, with a `SwingWorker`             |
| `Scheduler`             | Interface: run a task once after a delay (lets the tests move a clock of their own) |
| `SwingTimerScheduler`   | The real `Scheduler`, with a `javax.swing.Timer` that does not repeat |
| `GuiLauncher`           | Interface: open the window (lets the tests check `--gui` without a screen) |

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

The simulated service used with `--mock` assigns every request at once,
so the program never waits there. The waiting is switched on only in the tests,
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

The simulated service used with `--mock` never fails. In the tests it is
set up to fail one call with `failOnRequest(n)` or `failOnStatusCheck(n)`.

`RestAssignmentService` throws `ServiceUnavailableException` for every
failure of the central system (see the table in
[REST contract](#rest-contract)), so the console treats them all the same
way. Only a 400 (with the central system's reason, or a general one) and
a 404 on a status check are refusals that the user is shown.

If the thread is interrupted during an HTTP call, the call ends as "not
responding" and the thread stays interrupted: `AssignmentService` cannot
throw `InterruptedException`, and the console code was not to change.

## The window (`--gui`)

```
+---------------------------------------------------+
|  Elevator interface - floor 0 (floors 0 to 199).  |
|                                                   |
|          Type your floor and press Enter          |
|          Destination floor: [ 125 ]  [Go]         |
|                                                   |
|                                                   |
|                                                   |
|                                          [Exit]   |
+---------------------------------------------------+
```

The instruction "Type your floor and press Enter" is above the field, in
larger letters than the messages. It used to be "Enter your destination
floor." in the message area, under the field. In a test with real users
(27/12/2026) one person did not understand at first what to do and took
18 s for the first task, so it was moved to where the user looks first.
It is shown whenever a floor can be typed, also after a refusal or "not
responding", together with the message. It is hidden while a request is
in progress or waits, and while an assigned elevator is shown, so that
it does not ask a user who is served to type again.

There are no buttons for the floors or the digits: the user types the
destination floor in the field with the keyboard and presses Go or Enter,
as in the console. The field takes at most 9 characters, more than any
floor number needs. What is typed is checked as in the console, with the
same messages: spaces around it are ignored, text that is not a whole
number gets "is not a floor number", and the floor is checked with
`AssignmentRequest` and `BuildingConfiguration` (out of range, already
on the floor) without calling the central system. The console's parsing
(`ConsoleUserInterface.parseFloor`) is used for it, so the two cannot
drift apart.

Apart from the instruction, it behaves as the console does and shows the
same messages:

- An assigned elevator is shown as a large letter, with "Take elevator
  X.".
- If no elevator is free, the wait message is shown and the request's
  status is checked 2 s after each answer, for as long as it takes; the
  field and Go stay off meanwhile. The request code is never shown.
- If the service does not answer, on the request or while waiting, "The
  elevator system is not responding. Please try again." is shown, the
  field works again and the destination stays typed: Go tries again.
- A refusal (out of range, already on the floor, refused by the central
  system) shows its message.
- 10 s after a result (`RESULT_DISPLAY_TIME`) the screen clears for the
  next user. Typing before then clears it at once, so the next
  user never waits for it and a longer time costs nothing, while a
  shorter one could leave a slow reader without their letter.
- While a result is shown, the destination in the field is selected,
  so what the next user types replaces it.
- The Exit button asks "Close the elevator interface?" with Yes and No; Yes ends the program with exit code 0, as
  "quit" does in the console. The question is there because the screen
  stands at the floor, where a passenger could touch Exit by mistake and
  close the station for everyone; No is the default answer, so an Enter
  pressed by mistake does not close it either. Exit works even while the
  input is off, so the program can always be closed.
- Closing the window with its close button also ends the program with
  exit code 0.

### Why the window never freezes

- `DestinationScreen` never calls the service itself. Every call goes
  through the `BackgroundCaller`. `SwingWorkerCaller` makes it in
  `doInBackground()`, on a worker thread, and hands the outcome over in
  `done()`, on the event dispatch thread (EDT). A REST call that takes
  the full 2 + 5 s of the time limits therefore never runs on the EDT.
- The pauses are `javax.swing.Timer`s, which fire on the EDT. All they do
  there is start the next call, again through the `BackgroundCaller`.
  So the EDT only changes texts and starts timers.
- Everything that touches `DestinationScreen` (typing, Go, `done()`,
  timers) runs on the EDT, so it needs no locking.
- At most one call is in progress at a time: the field and Go are off,
  and typing and Go are ignored, until its outcome has arrived. So the simulated
  service, which is not thread-safe, is never called by two threads at
  once.
- The timer does not repeat: the next status check is scheduled only
  after the answer to the last one, as the console pauses and then
  checks. A slow central system cannot pile checks up.
- If the service throws an exception it was not expected to (a
  `RuntimeException`), the console would end, but the window would keep
  its input off for good. `SwingWorkerCaller` hands it on as a
  `ServiceUnavailableException`, so the user is told that the system
  does not respond and can try again. An `Error` is thrown again.

The test `serviceIsCalledOnlyWhenTheBackgroundCallRuns` checks that the
screen never calls the service itself, and `SwingWorkerCallerTest` checks,
without a screen, that the real caller makes the call away from the EDT
and hands the outcome over on the EDT. Its tests wait for the outcome
with a latch; the latch's 10 s limit is only a safety net, so that a
broken caller fails the test instead of hanging the build.

`DestinationPanelTest` checks that the field and Go are off, with a wait
cursor, while a call is in progress, and on again once its outcome has
arrived, and that the window has no buttons but Go and Exit.

### Checked by hand

Making the window itself (`SwingUserInterface`) is not unit-tested (see
[Quality tools](#quality-tools)). The window was checked by hand:

- with `--gui --mock` it opens and gives elevators, with the refusal
  messages and the clearing of the screen as described above;
- with `--gui` and the central system not running, it shows "not
  responding";
- with `--gui --host 10.255.255.1`, an address that never answers, it
  shows "not responding" once the 2 s connection time limit runs out;
- Exit asks for confirmation: No keeps the window open, Yes closes it.

## Handled cases

- Valid destination -> assigned elevator letter
- No elevator free -> "Please wait" message, status checked every 2 s
  until an elevator is assigned, then the assigned elevator letter
- Non-numeric input -> hint, loop continues
- Floor out of range -> range message, loop continues
- Origin == destination -> "already on floor N" message
- Service does not answer, on request or while waiting -> "not
  responding, please try again" message, loop continues (without
  `--mock`: no connection within 2 s, no answer within 5 s, an error
  status or an answer that cannot be read)
- Central system refuses the request (400) -> its reason (or "refused
  this request" if it gives none), loop continues
- Bad argument, a value outside its limits, or a host that is not a host
  name or IP address -> error + usage, exit code 2
- `--gui` on a machine without a screen -> error, exit code 1
