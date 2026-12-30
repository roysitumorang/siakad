# Classes and their sessions

Which courses are taught in a semester, by whom, when and where, and what happened in each session.

## Words

- **Class**: one group of a course in a semester, such as IF101 A, with lecturers (the first is the coordinator) and a number of seats.
- **Meeting**: a time every week, in a room, or online without one. Weekday 1 is Monday.
- **Session (pertemuan)**: a meeting that took place, with its topic and who was there: `present` (hadir), `sick`, `excused` (izin) or `absent` (alpa).

## Rules

- **CLS-01** The room of a class has at least as many seats as the class.
- **CLS-02** A room has one class at a time. PostgreSQL refuses a second one, also from another request at the same moment.
- **CLS-03** So does a lecturer, whichever of the lecturers of the class they are.
- **CLS-04** Who teaches is a lecturer (HR-05) who doesn't leave before the semester ends.
- **CLS-05** Once a student chose the class its timetable stays, and it can't be deleted. The name, the lecturers and the seats can still change, but never below the seats taken. The semester and the course never change.
- **CLS-06** Once its grades are published, nothing about a class changes.
- **SES-01** Lecturers write down the sessions of their own classes. The academic office can do it for them, with `lecturer_id`.
- **SES-02** A session was on a day of the semester, not in the future, and not on a day when the lecturer was on leave.
- **SES-03** Only students with an approved study plan are marked. Attendances can be corrected until the grades are published.
- **SES-04** The attendance of a student is the share of the sessions they weren't `absent` from, rounded down. Who isn't marked was absent.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/classes` | everyone signed in | filters: `period_id`, `course_id`, `lecturer_id` |
| `POST /v1/classes` | admin, academic | see the example |
| `GET /v1/classes/{id}` | everyone signed in | with lecturers and meetings |
| `PUT /v1/classes/{id}` | admin, academic | like creating; CLS-05 |
| `DELETE /v1/classes/{id}` | admin, academic | CLS-05 |
| `GET /v1/classes/{id}/sessions` | admin, academic, lecturer | by number |
| `POST /v1/classes/{id}/sessions` | admin, academic, lecturer | `number`, `held_on`, `topic`, `lecturer_id`, `attendances` (optional: `enrollment_id`, `status`) |
| `DELETE /v1/class_sessions/{id}` | admin, academic | a session typed in by mistake, with its attendances |
| `GET /v1/class_sessions/{id}/attendances` | admin, academic, lecturer | every student of the class; `status` is null for one who isn't marked |
| `PUT /v1/class_sessions/{id}/attendances` | admin, academic, lecturer | `attendances`: one or more; the others stay |

## Example

```json
POST /v1/classes
{"period_id": "…", "course_id": "…", "name": "A", "capacity": 40, "lecturer_ids": ["…"],
 "meetings": [{"room_id": "…", "weekday": 1, "starts_at": "08:00", "ends_at": "10:30"}]}
```

## Where to look

`ClassController` → `ClassSanitizer` → `ClassService` → `ClassRepository`. The constraints `class_meetings_room_overlap` and `lecturer_schedules_overlap` are CLS-02 and CLS-03. Tables: `classes`, `class_lecturers`, `class_meetings`, `lecturer_schedules`, `class_sessions`, `student_attendances`. Tests: `ClassApiTest`.
