# Notifications

Warnings for everyone with a role, read in the app.

| Kind | For | When |
|---|---|---|
| `contract_ending` | hr | a fixed-term contract ends within `reminder_days`, with no new one after it |
| `accreditation_expiring` | academic | the accreditation of a study program ends within `reminder_days`, or has ended |
| `grades_late` | academic | a class isn't graded after `grading_ends_on` |

## Rules

- **NTF-01** Every day at 06:00, university time, we look for what ends or is late, over working employees and open semesters. Each warning is written once for each date.
- **NTF-02** A notification belongs to a role: its people see it and mark it as read, for all of them. An admin sees all.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/notifications` | everyone signed in | the newest first; filter: `unread=true` |
| `POST /v1/notifications/{id}/read` | everyone signed in | NTF-02 |

## Where to look

`Application.remind` calls `remindEndingContracts`, `remindExpiringAccreditations` and `remindLateGrades`; `NotificationService.notifyOnce` keeps a warning from coming twice (the constraint `notifications_occasion_key`). Table: `notifications`. Tests: `EmployeeApiTest`, `AcademicApiTest`.
