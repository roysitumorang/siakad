# Graduations

The end of a study (yudisium): the student asks, the academic office decides.

## Words

- **Predicate**: `cum_laude` (dengan pujian), `very_satisfactory` (sangat memuaskan), `satisfactory` (memuaskan) or `none`.

  ```
  requested ──▶ approved
      └───────▶ rejected (the student may ask again)
  ```

## Rules

- **GRA-01** To graduate a student has passed the `required_credits` of the program and every required course of their curriculum, with at least `minimum_gpa`.
- **GRA-02** Nothing is open: no class without a grade, no unpaid invoice. And the study program is accredited on that day. Everything that is missing is told at once.
- **GRA-03** The approval checks all of it again, gives out a diploma number that nobody has, keeps the credits, the average and the predicate of that day, and makes the student `graduated`.
- **GRA-04** The predicate:

  | | d3, d4, s1 | s2, s3, profession |
  |---|---|---|
  | `cum_laude` | above 3.50, within `normal_semesters` | above 3.75, within `normal_semesters` |
  | `very_satisfactory` | above 3.00 | above 3.50 |
  | `satisfactory` | from 2.76 | from 3.00 |

  Compare it with your university's regulations; it is in one method, `Graduation.Predicate.of`.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/graduations` | admin, academic | filters: `status`, `student_id` |
| `POST /v1/graduations` | admin, student | `thesis_title` |
| `GET /v1/graduations/mine` | admin, student | the newest first |
| `GET /v1/graduations/eligibility` | admin, student | what is missing; empty when the student can ask |
| `POST /v1/graduations/{id}/approve` | admin, academic | `diploma_number`, `graduated_on` |
| `POST /v1/graduations/{id}/reject` | admin, academic | `note` |

## Example

```json
GET /v1/graduations/eligibility
{"total_credits": 140, "cumulative_gpa": 3.41,
 "missing": ["140 of 144 credits are passed", "required courses aren't passed: IF499", "an invoice isn't paid"]}
```

## Where to look

`GraduationService.check` is GRA-01 and GRA-02. Table: `graduations`. Tests: `ResultApiTest`, `AcademicRulesTest`.
