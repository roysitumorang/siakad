# Students

Who studies here, and how each semester went.

## Words

- **Student number (NIM)**: given out at the admission.
- **Advisor (dosen PA)**: the lecturer who approves the study plans.
- **Semester of a student (AKM in PDDikti)**: one row per student and semester, with a status and the averages.

  | Status | Means |
  |---|---|
  | `active` | paid the tuition, or is in a short term |
  | `on_leave` | on leave (cuti akademik) |
  | `inactive` | did neither before the semester was closed |

## Rules

- **STU-01** The student number is the year of entry (2 digits), the code of the program and a serial number (4 digits): `27552010001`. Students admitted at the same moment get different numbers. So the program and the semester of entry never change.
- **STU-02** The curriculum is one of the program, the advisor a lecturer who works here, the national id number (NIK) 16 digits. Nobody studies the same program twice at the same time.
- **STU-03** The number of a semester counts the regular semesters since the entry, also inactive ones, without those on leave.
- **STU-04** A leave is for a regular semester that isn't paid, has no study plan and isn't closed, for at most `maximum_leave_semesters`. It cancels the invoice.
- **STU-05** Lecturers see only their advisees, students only themselves. Only the academic office sees the national id number, birth data, the mother's name and the address.
- **STU-06** A student is `active` until they graduate (GRA-03), are dropped out or resign. That is final. Their account still works, to read.
- **STU-07** With a `password` the admission also makes the account; the username is the student number.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/students` | admin, academic, finance, lecturer | filters: `q`, `study_program_id`, `status`, `advisor_id`; STU-05 |
| `POST /v1/students` | admin, academic | see the example |
| `GET /v1/students/me` | admin, student | the own record |
| `PUT /v1/students/me/contact` | admin, student | `email`, `phone`, `address` |
| `GET /v1/students/me/semesters` | admin, student | the first semester first |
| `GET /v1/students/me/results` | admin, student | the results of `period_id` (KHS), see 12-results.md |
| `GET /v1/students/me/transcript` | admin, student | see 12-results.md |
| `GET /v1/students/{id}` | admin, academic, finance, lecturer | STU-05 |
| `PUT /v1/students/{id}` | admin, academic | like creating, without the password |
| `POST /v1/students/{id}/leave` | admin, academic | `status` (`dropped_out` or `resigned`), `left_on`, `reason`; STU-06 |
| `GET /v1/students/{id}/semesters` | admin, academic, lecturer | the first semester first |
| `POST /v1/students/{id}/semester_leaves` | admin, academic | `period_id`, `reason`; STU-04 |
| `GET /v1/students/{id}/results` | admin, academic, lecturer | of `period_id` |
| `GET /v1/students/{id}/transcript` | admin, academic, lecturer | see 12-results.md |

## Example

```json
POST /v1/students
{"full_name": "Siti Aminah", "national_id_number": "1271015705090001", "birth_place": "Medan",
 "birth_date": "2009-05-17", "gender": "female", "mother_name": "Nurhayati", "email": "siti@example.ac.id",
 "phone": "081234567890", "study_program_id": "…", "curriculum_id": "…", "entry_period_id": "…",
 "entry_path": "snbt", "advisor_id": "…", "tuition_group": 3, "password": "cmFoYXNpYTEyMw=="}
```

## Where to look

`StudentController` → `StudentSanitizer` → `StudentService` → `StudentRepository`. `takeNextNumber` is STU-01, `SEMESTER_NUMBER` STU-03. Tables: `students`, `student_number_counters`, `student_semesters`. Tests: `StudentApiTest`, `AcademicRulesTest`.
