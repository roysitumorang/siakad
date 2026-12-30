# Academic structure

What is taught, where, and when: faculties, study programs, courses, curricula, rooms and semesters.

## Words

- **Study program (prodi)**: belongs to a faculty; says what a student needs to graduate: `required_credits`, `minimum_gpa`, and the `normal_semesters` it plans.
- **Course (mata kuliah)**: with theory and practice credits. Without a `study_program_id` it is for the whole university, such as Pancasila.
- **Curriculum**: the courses of a program, each with its planned semester, required or elective.
- **Semester (`academic_periods`)**: `odd` (ganjil), `even` (genap) or `short` (antara). Its code is the one of PDDikti: 20271 is the odd semester of 2027/2028.

## Rules

- **ACD-01** The code of a program is 2 to 6 digits, because it is a part of student numbers. A faculty with programs and a program with active students can't be deleted.
- **ACD-02** A course has at least one credit. Once it has a class its credits stay, because averages of the past were calculated with them: a course with other credits is a new course.
- **ACD-03** A course can have prerequisites, but never need itself, directly or through others. A course that a curriculum or another course needs can't be deleted.
- **ACD-04** A curriculum stays with its program, names each course once, and can't be deleted once it has students.
- **ACD-05** A year has each term once, and no two semesters share a day; PostgreSQL refuses it. Students make study plans from `plan_starts_on` to `plan_ends_on`, lecturers publish grades until `grading_ends_on`.
- **ACD-06** A semester is closed after its last day, when every class with students is graded. Then nothing in it changes any more, except by a correction (GRD-05). Active students who didn't register become `inactive` in it.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/faculties` | everyone signed in | filter: `q` |
| `POST /v1/faculties` | admin, academic | `code`, `name`, `dean_id` (an employee, optional) |
| `PUT /v1/faculties/{id}` | admin, academic | like creating |
| `DELETE /v1/faculties/{id}` | admin, academic | ACD-01 |
| `GET /v1/study_programs` | everyone signed in | filters: `q`, `faculty_id` |
| `POST /v1/study_programs` | admin, academic | see the example |
| `GET /v1/study_programs/{id}` | everyone signed in | one program |
| `PUT /v1/study_programs/{id}` | admin, academic | like creating; a new code is for new students |
| `DELETE /v1/study_programs/{id}` | admin, academic | ACD-01 |
| `GET /v1/courses` | everyone signed in | filters: `q`, `study_program_id` |
| `POST /v1/courses` | admin, academic | `study_program_id` (optional), `code`, `name`, `theory_credits`, `practice_credits`, `prerequisite_ids` |
| `GET /v1/courses/{id}` | everyone signed in | one course |
| `PUT /v1/courses/{id}` | admin, academic | like creating; ACD-02 |
| `DELETE /v1/courses/{id}` | admin, academic | ACD-03 |
| `GET /v1/curricula` | everyone signed in | filter: `study_program_id` |
| `POST /v1/curricula` | admin, academic | `study_program_id`, `name`, `start_year`, `courses` (`course_id`, `semester`, `is_required`) |
| `GET /v1/curricula/{id}` | everyone signed in | with its courses |
| `PUT /v1/curricula/{id}` | admin, academic | like creating |
| `DELETE /v1/curricula/{id}` | admin, academic | ACD-04 |
| `GET /v1/rooms` | everyone signed in | filter: `q`, in the code |
| `POST /v1/rooms` | admin, academic | `code`, `building`, `capacity` |
| `PUT /v1/rooms/{id}` | admin, academic | like creating |
| `DELETE /v1/rooms/{id}` | admin, academic | only without classes in an open semester |
| `GET /v1/academic_periods` | everyone signed in | the newest first |
| `POST /v1/academic_periods` | admin, academic | `year`, `term`, and the dates of ACD-05 with `starts_on`, `ends_on` |
| `GET /v1/academic_periods/current` | everyone signed in | the one of today |
| `GET /v1/academic_periods/{id}` | everyone signed in | one semester |
| `PUT /v1/academic_periods/{id}` | admin, academic | moves the dates |
| `POST /v1/academic_periods/{id}/close` | admin, academic | ACD-06 |

## Example

```json
POST /v1/study_programs
{"faculty_id": "…", "code": "55201", "name": "Teknik Informatika", "degree": "s1", "required_credits": 144,
 "minimum_gpa": 2.0, "normal_semesters": 8, "accreditation": "excellent", "accreditation_expires_on": "2030-08-17"}
```

## Where to look

`AcademicService` has faculties, programs, rooms and semesters; `CourseService` courses and curricula. `CourseRepository.needsItself` is ACD-03, a recursive query. Tables: `faculties`, `study_programs`, `courses`, `course_prerequisites`, `curricula`, `curriculum_courses`, `rooms`, `academic_periods`. Tests: `AcademicApiTest`, `SanitizerTest`.
