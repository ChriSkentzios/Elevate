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
| `AssignmentService`     | Interface: `requestElevator(request) -> elevator letter` |
| `MockAssignmentService` | Simulated assignment (round-robin A, B, …)               |
| `AssignmentRequest`     | Validated origin + destination floors                    |
| `BuildingConfiguration` | Floor bounds; validates floors                           |
| `ElevatorRequestException` | A request could not be served (shown to the user)     |

### Next step (when the REST contract is agreed)

Add `RestAssignmentService implements AssignmentService` that submits the
request over HTTP to the central control system and returns the assigned
elevator letter. Replace the one line in `Main` that constructs
`MockAssignmentService` (marked with a `TODO`). Nothing else changes.

## Handled cases

- Valid destination -> assigned elevator letter
- Non-numeric input -> hint, loop continues
- Floor out of range -> range message, loop continues
- Origin == destination -> "already on floor N" message
- Bad argument, or a value outside its limits -> error + usage, exit code 2
