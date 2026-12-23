# Elevate

Σύστημα ελέγχου ανελκυστήρων με **destination dispatch**, ομαδική εργασία
του μαθήματος Προγραμματισμός ΙΙ (ΟΠΑ).

Ο επιβάτης δηλώνει στον όροφο πού θέλει να πάει, πριν μπει σε ανελκυστήρα.
Το σύστημα διαλέγει ανελκυστήρα και του λέει σε ποιον να πάει (π.χ. «B»).
Έτσι οι επιβάτες με κοντινούς προορισμούς ομαδοποιούνται και γίνονται
λιγότερες στάσεις.

## Τα κομμάτια

Κάθε κομμάτι είναι ξεχωριστό πρόγραμμα (Maven module) και μιλά με τα άλλα
με REST πάνω σε HTTP, όπως ορίζει η σύμβαση [`docs/rest-api.md`](docs/rest-api.md).

```
 διεπαφή χρήστη ──POST /requests──▶ κεντρικό σύστημα ──POST /assignments──▶ ανελκυστήρας A, B, ...
                                    (8080)            ◀──POST /events────── (8081, 8082, ...)
 αξιολόγηση ──/config, /reset, /requests──▶ κεντρικό                │
 (8070)     ◀──────────────POST /events─────────────────────────────┘
```

| Module | Τι κάνει | Java | Κύρια κλάση |
|---|---|---|---|
| [`central-control`](central-control) | Δέχεται τα αιτήματα, διαλέγει ανελκυστήρα με τον αλγόριθμο κόστους, κρατά ουρά αναμονής (έως 50) και στέλνει τις εντολές στους ανελκυστήρες. | 27 | `central.CentralCostRestServer` |
| [`elevator-control`](elevator-control) | Ένας ανελκυστήρας ανά πρόγραμμα: εκτελεί τις στάσεις, δείχνει την κατάστασή του και στέλνει γεγονότα (`PICKED_UP`, `DROPPED_OFF`, `IDLE`). Χωρητικότητα 12. | 17 | `rest.ElevatorRestServer` |
| [`elevator-ui`](elevator-ui) | Η διεπαφή του ορόφου: σε κονσόλα ή σε παράθυρο (`--gui`), και με `--mock` χωρίς κεντρικό. | 21 | `elevators.ui.Main` |
| [`evaluation-system`](evaluation-system) | Τρέχει σενάρια κίνησης (`morning`, `evening`, `random` ή CSV) και μετρά χρόνους αναμονής και διαδρομής. | 21 | `evaluation.EvaluationMain` |

Όροφοι 3–200 (από το 0), ανελκυστήρες 2–20 (γράμματα `A`–`T`).

## Τι χρειάζεται

- **JDK 27** (το `central-control` μεταγλωττίζεται για Java 27· τα άλλα
  τρέχουν με την ίδια JDK).
- **Maven 3.9** ή νεότερο. Αν δεν είναι στο `PATH`, υπάρχει μέσα στο
  IntelliJ IDEA, π.χ.
  `C:\Program Files\JetBrains\IntelliJ IDEA 2026.1\plugins\maven\lib\maven3\bin\mvn.cmd`.

## Build

Κάθε module γίνεται build μόνο του, μέσα στον φάκελό του:

```powershell
cd central-control;    mvn package; cd ..
cd elevator-control;   mvn package; cd ..
cd elevator-ui;        mvn package; cd ..
cd evaluation-system;  mvn package; cd ..
```

Κάθε build βγάζει στο `target/` ένα jar που τρέχει μόνο του με
`java -jar`. Του ανελκυστήρα έχει μέσα και τις βιβλιοθήκες του (Javalin,
Jackson).

Το `mvn package` τρέχει και τα tests. Τα `elevator-ui` και
`evaluation-system` έχουν και `mvn verify`, που προσθέτει Checkstyle,
SpotBugs και κάλυψη με JaCoCo (δες το README του καθενός).

## Εκκίνηση όλου του συστήματος (Windows)

Ο πιο απλός τρόπος είναι το script στη ρίζα, που κάνει build και ξεκινά τα
πάντα, το καθένα στο δικό του παράθυρο:

```powershell
.\start-system.bat
.\start-system.bat -Floors 20 -Elevators 4
.\start-system.bat -NoUi -Evaluation -Scenario morning -Passengers 20
.\start-system.bat -Stop
```

Όλες οι επιλογές του είναι στο [`docs/run-system.md`](docs/run-system.md).

## Εκκίνηση με το χέρι

Με την ίδια σειρά, το καθένα σε δικό του τερματικό, με τις ίδιες τιμές
`--floors` και `--elevators` παντού.

**1. Κεντρικό σύστημα** (θύρα 8080):

```powershell
cd central-control
java -jar target/central-control-1.0-SNAPSHOT.jar --floors 10 --elevators 2
```

**2. Ανελκυστήρες**, ένα πρόγραμμα για κάθε γράμμα (A → 8081, B → 8082, ...),
το καθένα σε δικό του τερματικό:

```powershell
cd elevator-control
java -jar target/elevator-control-1.0-SNAPSHOT.jar --elevator A --floors 10
java -jar target/elevator-control-1.0-SNAPSHOT.jar --elevator B --floors 10
```

Για να στέλνουν τα γεγονότα τους και στην αξιολόγηση, πρόσθεσε
`--evaluation http://localhost:8070`.

**3. Διεπαφή χρήστη**:

```powershell
cd elevator-ui
java -jar target/elevator-ui-0.1.0.jar --gui --floor 0 --floors 10 --elevators 2
```

Χωρίς `--gui` τρέχει στην κονσόλα. Με `--mock` δουλεύει χωρίς κεντρικό.

**4. Αξιολόγηση** (θύρα 8070), αφού τρέχουν τα 1 και 2 με `--evaluation`:

```powershell
cd evaluation-system
java -jar target/evaluation-system-0.1.0.jar --scenario morning --passengers 20 --floors 10 --elevators 2
```

Τα αποτελέσματα γράφονται στο `evaluation-system/results` σε CSV και JSON.

Λάθος όρισμα σε οποιοδήποτε πρόγραμμα: μήνυμα και exit code 2.

## Τεκμηρίωση

- [`docs/rest-api.md`](docs/rest-api.md): η σύμβαση REST ανάμεσα στα κομμάτια
  (διαδρομές, JSON, θύρες, ορίσματα).
- [`docs/run-system.md`](docs/run-system.md): το script εκκίνησης.
- Το README κάθε module: λεπτομέρειες, tests και εργαλεία ποιότητας.

## Πώς δουλεύουμε

- Κάθε αλλαγή γίνεται σε δικό της branch από το `main` και μπαίνει με pull
  request. Τίποτα απευθείας στο `main`.
- Η σύμβαση REST αλλάζει μόνο με pull request, μαζί με τον κώδικα που την
  υλοποιεί.
- Τα `target/` και `*.class` δεν μπαίνουν στο git.
