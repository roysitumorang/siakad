# Specifications

One file per feature. Each has the same parts:

1. **What it is for**, in a few sentences.
2. **Words** that have a special meaning.
3. **Rules**, each with a number such as `KRS-05`. The code that carries out a rule and the tests that check it name the same number, so `grep -rn KRS-05 .` shows the rule, its code and its tests.
4. **Routes**, with who may call them. An admin may call every route.
5. **Example**, with real requests.
6. **Where to look** in the code.

| File | Feature | Rules |
|---|---|---|
| [01-users.md](01-users.md) | accounts, roles, signing in | USR |
| [02-settings.md](02-settings.md) | settings, grading scale, credit limits | MST |
| [03-academic-structure.md](03-academic-structure.md) | faculties, study programs, courses, curricula, rooms, semesters | ACD |
| [04-students.md](04-students.md) | students, their semesters, leaves | STU |
| [05-employees.md](05-employees.md) | positions, employees, lecturers, contracts | HR |
| [06-payroll.md](06-payroll.md) | salaries and payslips | PAY |
| [07-attendance-and-leaves.md](07-attendance-and-leaves.md) | shifts, clocking in and out, leaves of employees | ATT, LEV |
| [08-tuition.md](08-tuition.md) | tuition (UKT), invoices, payments | FEE |
| [09-classes.md](09-classes.md) | classes, timetable, sessions, attendance of students | CLS, SES |
| [10-study-plans.md](10-study-plans.md) | study plans (KRS) | KRS |
| [11-grades.md](11-grades.md) | assessments, scores, publishing grades | GRD |
| [12-results.md](12-results.md) | averages (IPS, IPK), results (KHS), transcript | RES |
| [13-graduations.md](13-graduations.md) | graduation (yudisium) | GRA |
| [14-reports.md](14-reports.md) | students, tuition, teaching loads, grades | RPT |
| [15-events.md](15-events.md) | how modules tell each other things through Kafka | EVT |
| [16-notifications.md](16-notifications.md) | warnings for the staff | NTF |

## The year of a university

1. The academic office makes the semester and its classes (03, 09).
2. Finance makes the invoices; students pay, and that registers them (08).
3. Students choose classes, advisors approve (10).
4. Lecturers teach, mark who was there, give scores and publish grades (09, 11).
5. The averages follow by themselves (12). The office closes the semester (03).
6. After the last one the student graduates (13).

`SpecificationTest` keeps this true: it fails when a rule has no test, when the code names a rule that isn't written here, or when a route or its roles differ from the tables here.

## Every request and answer

- JSON in, JSON out. Send `Authorization: Bearer <id_token>`.
- Every answer has the same envelope, also an error:

  ```json
  {
    "request_id": "6ba3451b-ac73-483e-8481-2ac53f5e75a2",
    "request_url": "POST /v1/study_plans",
    "status_code": 422,
    "status": "Unprocessable Entity",
    "message": "the class is full",
    "timestamp": "2027-06-02T01:00:00Z",
    "latency": "7ms",
    "data": null
  }
  ```

- Send `X-Request-Id` to use your own id; it is in the answer and in the log.
- Times are RFC 3339 in UTC (`2027-06-02T01:00:00Z`); send them with any offset (`2027-06-02T08:00:00+07:00`). Dates are `2027-06-02`, and mean the university's day (`TIME_ZONE`).
- Money is whole rupiah. Scores, points and averages are numbers with at most two decimals.
- A `PUT` sends the whole record: a field that is left out becomes empty.
- Lists take `page` (from 1) and `limit` (1 to 100, 10 when missing) and answer `{"rows": [...], "page", "limit", "pages", "total"}`. `q` searches in the name.

| Status | Meaning |
|---|---|
| 200, 201 | done; 201 made something new |
| 204 | done, nothing to say |
| 400 | the request can't be read; `message` lists every wrong field |
| 401 | not signed in |
| 403 | signed in, but not with a role that may do this |
| 404 | there is no such record |
| 422 | a rule below says no; `message` says which |
| 500 | our mistake; look for the `request_id` in the log |

`GET /ping` and `GET /health` are for monitoring:

| Route | Who | What |
|---|---|---|
| `GET /ping` | public | the process runs |
| `GET /health` | public | the database answers too |
