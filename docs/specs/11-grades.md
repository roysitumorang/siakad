# Grades

From the scores of a class to a published grade.

## Words

- **Assessment**: a part of the final score with a weight: `coursework`, `midterm_exam` (UTS) or `final_exam` (UAS).
- **Gradebook**: all students of a class with their attendance, scores and grade. Until the grades are published, the grade is a preview.

## Rules

- **GRD-01** The weights of a class are 100 together. They are fixed once the first score is in. A score is 0 to 100 with at most two decimals.
- **GRD-02** The final score is Σ(score × weight) ÷ 100, rounded half up to two decimals; a missing score is 0. The grading scale (MST-02) gives the letter and the point.
- **GRD-03** For a student whose attendance (SES-04) is below `minimum_attendance_percent`, the final exam counts as 0.
- **GRD-04** Publishing fixes the grades and shows them to the students. Every assessment has at least one score by then. Lecturers publish until `grading_ends_on`, the academic office also later.
- **GRD-05** After that only the academic office corrects a grade, with a reason. `grade_corrections` keeps the old one and who changed it.

## Routes

| Route | Who | What |
|---|---|---|
| `PUT /v1/classes/{id}/assessments` | admin, academic, lecturer | `assessments`: all of them, `name`, `kind`, `weight` |
| `GET /v1/classes/{id}/gradebook` | admin, academic, lecturer | the assessments and the students |
| `PUT /v1/assessments/{id}/scores` | admin, academic, lecturer | `scores`: `enrollment_id`, `score`; the others stay |
| `POST /v1/classes/{id}/publish_grades` | admin, academic, lecturer | GRD-04 |
| `PUT /v1/enrollments/{id}/grade` | admin, academic | `score` (the final one), `reason`; GRD-05 |

## Example

Weights 30 (Tugas), 30 (UTS), 40 (UAS); scores 87.35, none, 70:

| | |
|---|---|
| 87.35 × 30 + 0 × 30 + 70 × 40 | 5,420.5 |
| Final score | 54.21, a D |
| The same, absent too often | 26.21, an E |

`AcademicRulesTest` runs exactly this.

## Where to look

`GradeCalculator` has all the arithmetic and no database: start there. `GradeService.publish` stores it. Tables: `assessments`, `scores`, `enrollments`, `grade_corrections`. Tests: `AcademicRulesTest`, `ResultApiTest`.
