# Settings

The numbers a university decides itself. They start with common values; an admin changes them without a new version of the program.

## Words

- **Credit (SKS)**: the weight of a course.
- **Grading scale**: which score gets which letter and point.
- **Credit limits**: how many credits a student may take, by the average of the semester before.

## Rules

- **MST-01** There is one row of settings:

  | Setting | At the start | Decides |
  |---|---|---|
  | `university_name`, `address`, `phone` | | |
  | `first_year_credits` | 20 | the most credits in semesters 1 and 2 (KRS-02) |
  | `short_term_credits` | 9 | the most credits in a short term (KRS-02) |
  | `minimum_attendance_percent` | 75 | below it the final exam doesn't count (GRD-03) |
  | `passing_grade_point` | 2.00 | a course is passed from this point on, a C |
  | `maximum_leave_semesters` | 2 | semesters of leave per student (STU-04) |
  | `reminder_days` | 30 | how early warnings come (NTF-01) |
  | `annual_leave_days` | 12 | annual leave per employee and year (LEV-01) |

- **MST-02** The grading scale goes from the best grade to the worst and ends at score 0, so every score has exactly one grade. Changing it leaves published grades as they are. At the start: A 4.00 from 85, A- 3.70 from 80, B+ 3.30 from 75, B 3.00 from 70, B- 2.70 from 65, C+ 2.30 from 60, C 2.00 from 55, D 1.00 from 40, E 0.
- **MST-03** The credit limits go from the highest average to 0. At the start: 24 from 3.00, 21 from 2.50, 18 from 2.00, 15 from 1.50, else 12.

**Compare all of these with your university's academic regulations (peraturan akademik) before the first semester.** Permendiktisaintek 39/2025, which the Permendiktisaintek 10/2026 changed, leaves much of this to the university.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/setting` | everyone signed in | the settings |
| `PUT /v1/setting` | admin | every field of MST-01 |
| `GET /v1/grade_scales` | everyone signed in | the best grade first |
| `PUT /v1/grade_scales` | admin | `grade_scales`: the whole scale, `letter`, `grade_point`, `minimum_score` |
| `GET /v1/credit_limits` | everyone signed in | the highest average first |
| `PUT /v1/credit_limits` | admin | `credit_limits`: all of them, `minimum_gpa`, `maximum_credits` |

## Example

```json
PUT /v1/credit_limits
{"credit_limits": [{"minimum_gpa": 3.0, "maximum_credits": 24}, {"minimum_gpa": 0, "maximum_credits": 18}]}
```

## Where to look

`SettingController` → `SettingSanitizer` → `SettingService` → `SettingRepository`; `GradeScale.of` and `CreditLimit.of` use them. Tables: `settings`, `grade_scales`, `credit_limits`. Tests: `AcademicApiTest`, `AcademicRulesTest`, `SanitizerTest`.
