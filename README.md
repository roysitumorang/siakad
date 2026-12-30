# siakad

The backend of an academic information system (sistem informasi akademik) for an Indonesian university: a JSON API for

- **academic affairs**: faculties, study programs, curricula, classes and timetables, study plans (KRS), attendance, grades, results (KHS, IPS, IPK), transcripts, graduation
- **tuition**: rates (UKT), invoices, payments, scholarships as discounts
- **human resources**: employees, lecturers (NUPTK, academic rank), contracts, attendance, leaves, payroll

Written in plain Java 25 without a framework, on PostgreSQL 19 and Kafka 4.4. The skeleton comes from [busify](https://github.com/roysitumorang/busify).

## Start here

1. [docs/DEVELOPER_GUIDE.md](docs/DEVELOPER_GUIDE.md): the layers, one request from start to end, how to add a feature.
2. [docs/specs](docs/specs/README.md): what each feature does, rule by rule, with its routes.
3. [docs/TESTING.md](docs/TESTING.md): running and writing tests.
4. [docs/LOAD_TEST.md](docs/LOAD_TEST.md): how it does in study plan week, and how to measure it.

## Requirements

| What | Version | For |
|---|---|---|
| JDK | 25 | building and running |
| Maven | 3.9 | building |
| PostgreSQL | 19, with ICU and `btree_gist` (contrib) | the database |
| Kafka | 4.4, with share groups on (they are in a new cluster) | events |

Libraries: the Vert.x PostgreSQL client, `kafka-clients`, Jackson for JSON, and JUnit for tests.

## Run it

```sh
docker compose up -d              # PostgreSQL and Kafka; or use your own
cp .env.sample .env
make build
make keys >> .env                 # the last line of a name counts
java -jar target/siakad.jar migration run
java -jar target/siakad.jar account create_admin admin "Your Name"
make run
curl localhost:8080/health
```

The server also updates the schema at every start.

Without Docker, create the database like this:

```sql
CREATE ROLE siakad LOGIN PASSWORD 'change-me';
CREATE DATABASE siakad OWNER siakad;
```

## Commands

| Command | Does |
|---|---|
| `make build` | `target/siakad.jar`, with its libraries in `target/libs` |
| `make test`, `make test-api` | see [docs/TESTING.md](docs/TESTING.md) |
| `make run` | starts the server; Ctrl-C or SIGTERM lets running requests finish |
| `make migration name=create_scholarships` | the two empty files of a migration, `.up.sql` and `.down.sql` |
| `make migration-down`, `make migration-down count=3` | undoes the last migrations; lists them and asks first. **It deletes the data of the tables it drops** |
| `make migration-status` | which migrations ran |
| `make routes` | every route and who may call it |

## In production

- Put nginx or another proxy with TLS in front; the server speaks plain HTTP.
- Several servers can run side by side. They share events and scheduled tasks by themselves. Each takes up to `DB_MAX_CONNECTIONS` + 1 connections.
- Start it with `java -XX:+UseSerialGC -Xmx128m -jar target/siakad.jar run`, like `make run` does: about 225 MB with 50 clients at once, 300 MB with 300. Read [docs/LOAD_TEST.md](docs/LOAD_TEST.md) before the first study plan week.
- `GET /health` answers 200 while the database does.
- Watch the topic `siakad-dead`: an event there failed five times ([docs/specs/15-events.md](docs/specs/15-events.md)).

### Going back to an older version

1. Back up the database.
2. Stop every server: a server that starts applies its migrations again.
3. With the **newer** jar, which has the files: `java -jar siakad.jar migration down <how many>`. `migration status` shows what is applied. Scripts add `--yes`.
4. Start the older jar.

A migration that only added something can usually stay. Once there is real data, a new migration that corrects the old one is safer than `down`.

## Before the first semester

The rules start with common values. Compare them with your university's academic regulations: the grading scale, the credit limits and the minimum attendance ([docs/specs/02-settings.md](docs/specs/02-settings.md)), and the predicates at graduation ([docs/specs/13-graduations.md](docs/specs/13-graduations.md)).

## Not in it yet

A web interface, the selection of new students (PMB), reporting to PDDikti and SISTER, a payment gateway for virtual accounts, printing (KHS, transcript, diploma), credits brought along by transfer students, the full workload of lecturers (BKD), and calculating PPh 21 and BPJS.
