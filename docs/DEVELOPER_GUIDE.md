# Developer guide

For someone who opens this project for the first time. It takes about an hour with the code next to it.

## 1. The layers

The skeleton is that of [busify](https://github.com/roysitumorang/busify), and the folders are those of [laukpauk](https://github.com/roysitumorang/laukpauk), in Java:

| Folder | Does | Never does |
|---|---|---|
| `controllers` | one class per feature: its routes, and one short method per route | rules, SQL |
| `sanitizers` | reads the JSON body, checks each field, answers 400 | reading the database |
| `services` | the rules and the transactions | SQL, HTTP |
| `repositories` | SQL, and turning rows into models | rules |
| `models` | records of data, and rules that need nothing else (`Transcript.average`) | anything with a database |
| `router` | the HTTP server, the table of routes, and `Application`, which puts everything together | |
| `migrations` | in `src/main/resources`: for each table a pair of SQL files, `.up.sql` and `.down.sql` | |
| `cron`, `cli`, `config`, `externals`, `helper` | scheduled tasks, commands, settings, Kafka's topics, small tools | |

There is no framework. Nothing is created by magic: open `Application` and you see every object being made, and who gets it.

## 2. Follow one request

`POST /v1/invoices/{id}/payments` with `{"method": "cash", "amount": 5000000}`:

1. `ApiServer.serve` gets the request on its own virtual thread. `Router.find` finds the route; `UserService.authenticate` turns the token into a `CurrentUser`; `Access` checks the role.
2. `InvoiceController.pay` is short: read the body, call the service, answer.
3. `InvoiceSanitizer.payment` reads `method`, `amount` and `reference`. Every wrong field is in one 400 answer.
4. `InvoiceService.pay` opens a transaction, locks the invoice, and checks the rule `FEE-03`. A broken rule throws `ApplicationException.ruleBroken("…")`, which becomes a 422.
5. `InvoiceRepository` writes the payment and the new status.
6. `EventService.publish` writes the event `invoice.paid` in the same transaction.
7. The transaction commits. The finance office gets its answer.
8. A moment later `EventRelay` sends the event to Kafka, `EventConsumer` receives it, and `StudentService.register` makes the student active in the semester.

Now read [08-tuition.md](specs/08-tuition.md) and `StudentApiTest` side by side: every rule there has a test.

## 3. PostgreSQL does the hard part

The driver is Vert.x's, not JDBC, so PostgreSQL's own features are at hand. We use them where Java alone would be wrong or slow:

| Feature | For |
|---|---|
| exclusion constraints on ranges | a room or a lecturer in two classes at once, two semesters or two leaves that overlap (`class_meetings_room_overlap`, `lecturer_schedules_overlap`, `academic_periods_overlap`, `leaves_overlap`) |
| `CHECK` on a counter | the last seat of a class (`classes_seats_check`) |
| `WITH RECURSIVE` | prerequisites that go in a circle |
| `WITHOUT OVERLAPS` | one contract at a time |
| `LISTEN` / `NOTIFY` | waking the event relay |
| `FOR UPDATE SKIP LOCKED` | several servers sharing the outbox |
| advisory locks | one server migrates, one server runs a scheduled task |
| `uuidv7()` | ids that sort by time |
| ICU collation `case_insensitive` | "Medan" = "MEDAN" |
| generated columns | the credits of a course, the code of a semester, the net pay |

A constraint's message for people is in `ConstraintMessages`. Add yours there when you add a constraint.

### Rules for SQL

- `$1, $2, …` for every value, never text put together from input.
- Inside `database.inTransaction(transaction -> …)` use only `transaction`. Using `database` there takes a second connection while holding the first, and under load everyone waits for everyone.
- Lock before you check: `lockInvoice`, then look at the status.
- Times are `bigint` nanoseconds, and `Instant` in Java. Days are `date` and `LocalDate`.
- Compare with a list by `= ANY($1)`.
- A `$n` next to a range needs its type: `valid_during @> $5::date`.
- Every value is a parameter, also a limit, so that PostgreSQL plans a statement once and not for every request.
- Enrollments, scores and student attendances grow every semester. A new filter on them needs an index; try it on the data of [LOAD_TEST.md](LOAD_TEST.md).
- Lists go through `PageQuery`, which finds the ids of the page before reading the rows.

### Migrations go up and down

`.up.sql` makes a change, `.down.sql` undoes it. `make migration-down` runs the last `down`. For every `down`:

- It brings back exactly the schema from before its `up`. `MigratorApiTest` compares the two for each migration.
- It also works when the `up` stopped halfway: `DROP TABLE IF EXISTS`, `CREATE INDEX IF NOT EXISTS`. The test runs each one twice.
- No `CASCADE`: if something still uses a table, that is a mistake to find, not to delete.
- It leaves extensions, because an administrator may have installed them.

On PostgreSQL a migration that fails is undone by its transaction, so no `down` runs by itself. That would even do harm: it could drop a table that was there before.

**If the database ever becomes MariaDB:** it has no transactions for schema changes, so a migration that fails stays half done. The `Migrator` must then run the `down` of the failed migration, and write each migration to the table `migrations` as soon as it is done. The `down` files are ready for that. The larger work is elsewhere: MariaDB has no exclusion constraints on ranges, which keep a room and a lecturer from being taken twice, and no `LISTEN`/`NOTIFY` or arrays. Those rules would move to Java, with locks.

## 4. Add a feature

Say, scholarships:

1. Write `docs/specs/17-scholarships.md`: words, rules (`SCH-01`), routes. Add `SCH` to the pattern in `SpecificationTest`.
2. `make migration name=create_scholarships`, write the table in the `.up.sql` and its undoing in the `.down.sql`.
3. `models/Scholarship.java`: a record, with `Input` and `Filter` inside.
4. `repositories/ScholarshipRepository.java`, `services/ScholarshipService.java`, `sanitizers/ScholarshipSanitizer.java`, `controllers/ScholarshipController.java`. Copy those of tuition rates: they are short.
5. Put them together in `Application`.
6. Tests: the rules that need no database in a unit test, the routes in an API test. Name the rule: `@DisplayName("SCH-01: …")`.
7. `make test`. `SpecificationTest` tells you what you forgot.

## 5. Conventions

- Code is in English. The Indonesian word of the university (KRS, UKT, dosen PA) is in the specification and in the comment of the model.
- Names say what a thing is, in full: `maximumCredits`, not `maxSks`. Times end in `At`, dates in `On`, flags start with `is` or `has`.
- Comments say why. What the code does, it says itself.
- `Log.error("Class-method", "ErrMethodThatFailed", exception)`, like in laukpauk.
- Errors for people come from `ApplicationException`. Any other exception is a mistake of ours: a 500 and a stack trace in the log, never details in the answer.
- Data is `record`s, which don't change.
- The current time comes from `CampusClock`, never from `Instant.now()`, so tests can move it.
