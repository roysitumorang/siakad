# Results

The averages of a student, the results of a semester (KHS) and the transcript.

## Words

- **`gpa`**: the average of one semester (IPS).
- **`cumulative_gpa`**: the average until then (IPK).
- **`total_credits`**: the credits passed until then.

## Rules

- **RES-01** An average is Σ(credits × point) ÷ Σ credits, rounded half up to two decimals. Failed courses count.
- **RES-02** In `cumulative_gpa` and the transcript each course counts once, with its best grade.
- **RES-03** A course brings credits when its point is at least `passing_grade_point`.
- **RES-04** The events `class.graded` and `grade.corrected` calculate all semesters of the students again, from the grades and not from the averages before. So the order of events doesn't matter, and a correction of an old grade reaches every later semester. The transcript is calculated when it is asked for.

The routes are with the students, in [04-students.md](04-students.md): `…/semesters`, `…/results?period_id=` and `…/transcript`.

## Example

IF101 (4 credits) with a C, 2.00, in semester 1; again with an A, 4.00, and IF102 (2 credits) with a B+, 3.30, in semester 2:

| Semester | `gpa` | `total_credits` | `cumulative_gpa` |
|---|---|---|---|
| 1 | 2.00 | 4 | 2.00 |
| 2 | (4 × 4.00 + 2 × 3.30) ÷ 6 = 3.77 | 6 | 3.77 |

`ResultApiTest` runs exactly this.

## Where to look

`Transcript` has all the arithmetic and no database: start there. `ResultService.recalculate` stores it in `student_semesters`. Tests: `AcademicRulesTest`, `ResultApiTest`.
