# Testing

| | Unit tests | API tests |
|---|---|---|
| Run | `make test` | `make test-api` |
| Need | nothing | PostgreSQL 19 and Kafka 4.4 |
| Take | seconds | about a minute |
| Check | rules, sanitizers, tokens, SQL helpers, that specifications and code agree | every route, constraint and event, through HTTP |
| Where | next to the class they test | `src/test/java/…/api`, tagged `api` |

GitHub runs both on every push to `dev` and on pull requests (`.github/workflows/test.yml`).

## Running the API tests

They start the whole server on a free port, so PostgreSQL and Kafka must run. With Docker:

```sh
docker compose up -d
docker compose exec postgres createdb -U siakad siakad_test
export TEST_DB_URL=postgresql://siakad:siakad@localhost:5432/siakad_test
export TEST_KAFKA_BROKERS=localhost:9092
make test-api
```

The database user must be allowed to create databases (`ALTER ROLE siakad CREATEDB;`, already so with Docker): the migration tests use `siakad_test_migrations`, which they create and drop.

**The test database is emptied at every start.** Its URL must contain `test`, or the tests refuse to run.

One class or one test: `mvn test -Dtest.groups=api -Dtest=StudyPlanApiTest#seats`.

## Writing one

- Name the rule in `@DisplayName`: `"KRS-05: of 30 students who want 10 seats at once, 10 get one"`. `SpecificationTest` looks for it.
- `CampusApiTest` makes what most tests need. `createCampus()` gives a study program with a lecturer, and an academic year of its own, because semesters can't overlap; the clock travels there. `createStudent`, `register` and `takeClasses` go from the admission to an approved study plan.
- `CLOCK` stands still until you move it: `travelTo(date)`. It starts at 2 June 2027, 08:00 in Jakarta, for every class.
- `.expect(422, "the class is full")` checks the status and a part of the message.
- What comes through Kafka takes a moment: `eventually("the student is active", () -> …)`.
