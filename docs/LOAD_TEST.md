# Load test

How the server does in study plan week, when every student comes at once, what the test found, and how to repeat it.

## Results

Measured on 30 December 2026 on one machine with 2 processor cores that ran everything: PostgreSQL 19.0, Kafka 4.4.0, the server and the test's 50 clients. Use the numbers to compare versions, not to size your server.

The data: 20,000 students in 40 programs, 360,000 graded enrollments from 3 years, and 3,840 open classes with 40 seats. Each client sends its next request at once, without the pauses of a person. "Before" is the first version of the backend. Each number is from one run, and runs differ.

| 50 clients | Before | After |
|---|---|---|
| finished study plans per second | 45 | 65 to 70 |
| the same, while others sign in (`morning`) | 2.7 | 47 to 49 |
| looking at the classes of a course, requests per second | 2,780 | 2,970 |
| sign-ins per second, nothing else running | 14 | 8 |
| sign-ins per second in `morning` | 10 | 3 |

| `krs`, after | p50 | p99 |
|---|---|---|
| choose a class | 70 ms | 124 ms |
| look at the classes of a course | 19 ms | 38 ms |
| open the plan | 43 ms | 81 ms |
| hand it in | 40 ms | 83 ms |

A study plan here is about 19 requests: reading, six classes, and handing it in. At 65 a second, 20,000 students would be done in about 5 minutes of work for this small machine.

- With 300 clients: 70 plans a second, no error, choosing a class takes 455 ms (p50) and 702 ms (p99).
- With 2,000 students on 384 classes, 110 classes filled up: 58 plans a second.
- Memory with a heap of 128 MB: about 225 MB with 50 clients, 299 MB with 300.
- After the runs that change plans, `check.sql` found no class with too many students, no wrong count of seats, no clash and no plan over its limit.

## What it found

1. **Sign-ins stopped everyone else.** Checking a password takes a core 0.17 s, on purpose, so that stolen hashes are hard to guess. Two at once took both cores, and choosing a class took 1.8 s. Now at most half of the cores check passwords (`PasswordHasher.CORES`); the others wait in line. **The price: sign-ins are slower**, 3 to 4 s in `morning` and about 9 s with 50 people in line. The check itself stays as strong as it was.
2. **The search for clashes read every meeting at the same hour**, of all semesters, while everyone who wanted the same class waited: 3 ms of the database for each class chosen, more than all other statements together. `StudyPlanRepository.findClash` now reads the few meetings of the plan and of the class first.
3. **Some queries weren't needed** for choosing a class: the classes of the plan were read twice too often, the settings once, and the credit limit was written when it hadn't changed.
4. **A full class was refused only at the end.** Now it is refused as soon as it is read. The seat itself is still taken at the end, by the constraint `classes_seats_check`.

## Before study plan week

- **Sign-ins need cores.** One core checks about 6 passwords a second, and half of the cores do it: 20,000 students take about 55 minutes on 2 cores and 14 minutes on 8. A token works for 12 hours (`ACCESS_TOKEN_AGE_MINUTES`), so ask students to sign in the evening before, or raise it for that week.
- Open the study plans by cohort, on different days, if you can: `plan_starts_on` is for everyone, so tell the cohorts when it is their turn.
- Repeat this test on the real server, with the database where it will be.

## What it doesn't show

- Students who come through a proxy with TLS, or from slow phones.
- Several servers, or a database on another machine. Choosing a class is about 20 short queries, one after the other, so the network between the two counts.
- Grading and invoices for the whole university at once.

## Repeating it

On a machine you can spare, with a **new** database, because the seed fills it, gives every student the admin's password and writes a token for each:

```sh
createdb -O siakad siakad_load
export DB_URL=postgresql://siakad:siakad@localhost:5432/siakad_load KAFKA_PREFIX=siakad-load
make build
java -jar target/siakad.jar migration run
java -jar target/siakad.jar account create_admin admin "Load test"
psql "$DB_URL" -f loadtest/seed.sql
java -XX:+UseSerialGC -Xmx128m -jar target/siakad.jar run
```

In another terminal, with the admin's password. The test signs tokens itself, so it needs the private key of the server. The last argument is optional and prints the server's memory (Linux):

```sh
export RSA_PRIVATE_KEY=$(grep '^RSA_PRIVATE_KEY=' .env | tail -1 | cut -d= -f2-)
java -cp 'target/libs/*' loadtest/LoadTest.java http://localhost:8080 admin PASSWORD krs 50 30 $(pgrep -f 'siakad.jar run')
psql "$DB_URL" -f loadtest/check.sql
```

| Scenario | What |
|---|---|
| `sign_in` | students sign in |
| `browse` | students look at the classes of a course |
| `krs` | students make their whole study plan, and all want class A first |
| `popular` | `krs` with the students of 4 programs only, so that classes fill up |
| `morning` | `krs`, while one client in five signs students in |

A student makes one plan, so seed a new database before each `krs`, `popular` and `morning`. The study plans of the seed are open for 3 weeks after it ran.
