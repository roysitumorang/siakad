# Study plans

What a student takes in a semester (KRS): chosen by the student, approved by the advisor.

## Words

- **Study plan**:

  ```
  draft ──submit──▶ submitted ──approve──▶ approved
    ▲                   │                     │
    └────send back──────┴─────────────────────┘
  ```

- **Enrollment**: one class in a study plan. Later it has the grade.

## Rules

- **KRS-01** Students make and change their plan from `plan_starts_on` to `plan_ends_on`, once they are `active` in the semester (FEE-04). The academic office can do it for them until the semester is closed.
- **KRS-02** The credits are limited. In a semester without earlier grades, `first_year_credits`. After that by the average of the last regular semester with grades (IPS), and in semester 2 also at most `first_year_credits`. In a short term, `short_term_credits`.
- **KRS-03** Every prerequisite of a course was passed before.
- **KRS-04** Two classes of a plan never meet at the same time.
- **KRS-05** A class takes as many students as it has seats. A seat is taken when the class is chosen, not when the plan is approved, and given back when the class is removed. However many ask at the same moment, never one too many.
- **KRS-06** A course is in the student's curriculum, and in a plan once. A course that was passed can be repeated; the best grade counts (RES-02).
- **KRS-07** A plan with at least one class is submitted; then the advisor approves it, or sends it back with a note. Only a draft can be changed. The academic office can do what the advisor does, and also send back an approved plan. None of this once a class in the plan is graded.
- **KRS-08** Students see their own plans, lecturers those of their advisees.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/study_plans` | admin, academic, lecturer, student | filters: `period_id`, `status`, `student_id`, `advisor_id`; KRS-08 |
| `POST /v1/study_plans` | admin, academic, student | `period_id`; the academic office adds `student_id` |
| `GET /v1/study_plans/{id}` | admin, academic, lecturer, student | with its classes, and their grades once published |
| `POST /v1/study_plans/{id}/classes` | admin, academic, student | `class_id` |
| `DELETE /v1/enrollments/{id}` | admin, academic, student | takes a class out of the plan |
| `POST /v1/study_plans/{id}/submit` | admin, academic, student | KRS-07 |
| `POST /v1/study_plans/{id}/approve` | admin, academic, lecturer | KRS-07 |
| `POST /v1/study_plans/{id}/send_back` | admin, academic, lecturer | `note` |

## Example

```sh
curl -X POST localhost:8080/v1/study_plans/$PLAN/classes -H "Authorization: Bearer $TOKEN" -d '{"class_id": "…"}'
```

The answer to the last seat's second student: 422, `the class is full`.

## Where to look

`StudyPlanService.addClass` has KRS-01 to KRS-06 in one place; `CreditLimit.of` is KRS-02. The seat is one `UPDATE` with the constraint `classes_seats_check`, late in the transaction, so that students who want the same class wait for each other as briefly as possible. Tables: `study_plans`, `enrollments`, `classes`. Tests: `StudyPlanApiTest`, where 30 students want 10 seats at once.
