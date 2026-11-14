# Elevator Testing & Evaluation System

Automated testing, scenario execution, and performance evaluation module for the destination-dispatch elevator system.

## Overview
This module evaluates the elevator control network under repeatable passenger traffic scenarios. It submits timed passenger requests to the central control system, collects execution events across each request lifecycle, and computes performance metrics within a configurable time limit.

## Responsibilities
- Execute repeatable passenger scenarios covering single, sequential, simultaneous, and opposite-direction calls.
- Communicate with the central control system and elevator controllers via REST to submit requests and capture lifecycle events (`SUBMITTED`, `ASSIGNED`, `PICKUP`, `ARRIVAL`).
- Calculate waiting times, total service times, completed requests, and incomplete requests upon timeout expiration.

## Requirements
- JDK 21 or higher
- Maven 3.9 or higher

## Build and Test
```bash
mvn test
mvn package
```

## Status
Initial module setup. REST communication endpoints will be integrated once the team communication contract is finalized.
