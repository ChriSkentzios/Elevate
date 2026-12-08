# Elevator Testing & Evaluation System

Automated testing, scenario execution, and performance evaluation module for the destination-dispatch elevator system.

## Overview
This module evaluates the elevator control network under repeatable passenger traffic scenarios. It submits timed passenger requests to the central control system, collects execution events across each request lifecycle, and computes performance metrics within a configurable time limit.

## Responsibilities
- Execute repeatable passenger scenarios: generated from a traffic profile and a seed (`morning`, `evening`, `random`) or read from a CSV file.
- Communicate with the central control system via REST (`GET /config`, `POST /reset`, `POST /requests`, `GET /requests`) and receive the elevators' events (`PICKED_UP`, `DROPPED_OFF`, `IDLE`) at `POST /events`, as in `docs/rest-api.md`.
- Calculate waiting, travel and total times (mean, median, 95th percentile, maximum), completed and unfinished requests after the time limit, rejected requests and requests per elevator.

## Requirements
- JDK 21 or higher
- Maven 3.9 or higher

## Build and Test
```bash
mvn verify    # tests, JaCoCo coverage, SpotBugs, Checkstyle report
```

Reports: `target/site/jacoco/index.html`, `target/reports/spotbugs.html`,
`target/checkstyle-result.xml`. SpotBugs findings fail the build; the
documented exceptions are in `spotbugs-exclude.xml`.

## Running

The central system and the elevators must be running first, and each
elevator must be started with `--evaluation http://localhost:8070` so that
it sends its events to the evaluation system too.

```bash
mvn package
java -jar target/evaluation-system-0.1.0.jar --scenario morning --passengers 20 --seed 42
```

| Option | Meaning | Default |
|---|---|---|
| `--central URL` | address of the central system | `http://localhost:8080` |
| `--port P` | port of `POST /events` | `8070` |
| `--scenario S` | `morning`, `evening`, `random` or a CSV file | `random` |
| `--passengers N` | passengers of a generated scenario (1-1000) | `20` |
| `--interval MS` | ms between two arrivals | `2000` |
| `--seed S` | seed of a generated scenario | `42` |
| `--timeout SEC` | time limit after the last request | `600` |
| `--output PATH` | result files `PATH.csv` and `PATH.json` | `results/<scenario>-<date-time>` |
| `--floors C`, `--elevators K` | expected building, checked against `GET /config` | not checked |

Exit codes: `0` after a run (also with unfinished requests), `2` for a
wrong argument, scenario file or a scenario that does not fit the
building, `1` if the central system does not answer, the reset fails, the
port is taken or the results cannot be written.

The port is `8070` and not `8090` of the contract, because with 10 or more
elevators elevator `J` listens on `8090`. The change of the contract is
pending the team's agreement.

### Scenario files

One passenger per line: time in ms from the start, start floor,
destination floor. The header is optional; lines starting with `#` are
skipped.

```
timeMs,startFloor,destinationFloor
0,0,7
2000,5,0
```

### Times

Requests are timed by this program's clock and pick-ups and drop-offs by
the elevator's (`timeMs` of the event). Both are the system clock of the
computer, so they agree when all programs run on one computer. On
different computers the clocks must be kept in step (e.g. NTP); a time
that comes out negative is reported as a warning. Events from before the
start of a scenario are ignored, because request ids start again from 1
after `POST /reset`.

Unfinished and rejected requests are counted separately and never enter
the time statistics, so an unfinished request is never a time of 0.
