# Reports

Numbers for the management, read straight from the tables.

## Rules

- **RPT-01** Students by program and status, today.
- **RPT-02** Tuition of a semester by program: billed − discounts − paid = outstanding. Cancelled invoices don't count.
- **RPT-03** The teaching load of a semester by lecturer. Lecturers who share a class share its credits equally; `session_count` is what each taught. Teaching is only one part of the workload of a lecturer (BKD): research and community service aren't here.
- **RPT-04** How often each grade was published in a semester, of all courses or of one.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/reports/students` | admin, academic, finance | RPT-01 |
| `GET /v1/reports/tuition` | admin, finance | `period_id` |
| `GET /v1/reports/teaching_loads` | admin, academic, hr | `period_id` |
| `GET /v1/reports/grades` | admin, academic | `period_id`, `course_id` (optional) |

## Where to look

`ReportController` → `ReportService` → `ReportRepository`. Tests: `ResultApiTest`.
