-- Data for the load test: 40 study programs with 48 courses each, 20,000 students in 4 cohorts, 3 years of graded
-- classes (360,000 enrollments), and 3,840 classes in a semester whose study plans are open today. Run it on a new
-- database after the migrations and after creating the admin (see docs/LOAD_TEST.md). Never on a database you want to
-- keep: every student gets the admin's password, and a token whose id is the id of the account.
\set ON_ERROR_STOP on
BEGIN;
SELECT setseed(0.5);
INSERT INTO faculties (code, name, created_at, updated_at)
SELECT 'F' || n, 'Faculty ' || n, 0, 0 FROM generate_series(1, 10) AS n;
INSERT INTO study_programs (faculty_id, code, name, degree, required_credits, minimum_gpa, normal_semesters
    , accreditation, accreditation_expires_on, created_at, updated_at)
SELECT faculties.id, (55000 + n)::text, 'Program ' || n, 's1', 144, 2, 8, 'excellent', '2099-12-31', 0, 0
FROM generate_series(1, 40) AS n JOIN faculties ON faculties.code = 'F' || (n % 10 + 1);

-- 6 courses of 3 credits in each of 8 semesters; from semester 2 on, each needs the one before it
INSERT INTO courses (study_program_id, code, name, theory_credits, practice_credits, created_at, updated_at)
SELECT id, code || '-' || semester || number, 'Course ' || semester || number, 3, 0, 0, 0
FROM study_programs, generate_series(1, 8) AS semester, generate_series(1, 6) AS number;
CREATE TEMPORARY TABLE plan_courses AS
SELECT id AS course_id, study_program_id, left(right(code, 2), 1)::integer AS semester, right(code, 1)::integer AS number
FROM courses;
INSERT INTO course_prerequisites (course_id, prerequisite_id)
SELECT later.course_id, earlier.course_id
FROM plan_courses AS later
JOIN plan_courses AS earlier
    ON earlier.study_program_id = later.study_program_id AND earlier.number = later.number
    AND earlier.semester = later.semester - 1;
INSERT INTO curricula (study_program_id, name, start_year, created_at, updated_at)
SELECT id, 'Curriculum', 2020, 0, 0 FROM study_programs;
INSERT INTO curriculum_courses (curriculum_id, course_id, semester, is_required)
SELECT curricula.id, course_id, semester, true
FROM plan_courses JOIN curricula ON curricula.study_program_id = plan_courses.study_program_id;

-- 24 lecturers and 24 rooms for each program
INSERT INTO positions (name, job_type, created_at, updated_at) VALUES ('Lecturer', 'lecturer', 0, 0);
INSERT INTO employees (position_id, employee_number, full_name, national_id_number, birth_date, phone, joined_on
    , created_at, updated_at)
SELECT positions.id, code || '-' || n, 'Lecturer ' || code || '-' || n, code || lpad(n::text, 11, '0'), '1980-01-01'
    , '0812', '2010-01-01', 0, 0
FROM positions, study_programs, generate_series(1, 24) AS n;
INSERT INTO lecturers (employee_id, study_program_id, lecturer_type, academic_rank, highest_degree, updated_at)
SELECT employees.id, study_programs.id, 'permanent', 'lektor', 's3', 0
FROM employees JOIN study_programs ON study_programs.code = split_part(employee_number, '-', 1);
INSERT INTO rooms (code, building, capacity, created_at, updated_at)
SELECT employee_number, 'A', 40, 0, 0 FROM employees;

-- semester 0 began a week ago and its study plans are open for a month; 1 to 6 are the ones before it, all closed
CREATE TEMPORARY TABLE load_periods AS
SELECT ago, current_date - 7 - ago * 180 AS starts_on, extract(year FROM current_date)::integer - (ago + 1) / 2 AS year
    , CASE WHEN ago % 2 = 0 THEN 'odd' ELSE 'even' END AS term
FROM generate_series(0, 6) AS ago;
INSERT INTO academic_periods (year, term, starts_on, ends_on, plan_starts_on, plan_ends_on, grading_ends_on, closed_at
    , created_at, updated_at)
SELECT year, term, starts_on, starts_on + 170, starts_on, starts_on + 30, starts_on + 175
    , CASE WHEN ago > 0 THEN 0 END, 0, 0
FROM load_periods ORDER BY ago DESC;
CREATE TEMPORARY TABLE periods AS
SELECT academic_periods.id AS period_id, ago
FROM load_periods JOIN academic_periods USING (starts_on);

-- cohort 0 is new, cohort 3 is in semester 7: 125 students per cohort and program
INSERT INTO students (student_number, full_name, national_id_number, birth_place, birth_date, gender, mother_name, email
    , phone, study_program_id, curriculum_id, entry_period_id, entry_path, advisor_id, tuition_group, status
    , created_at, updated_at)
SELECT substr((extract(year FROM current_date)::integer - cohort)::text, 3) || study_programs.code || lpad(n::text, 4, '0')
    , 'Student ' || study_programs.code || '-' || cohort || '-' || n
    , study_programs.code || cohort || lpad(n::text, 10, '0'), 'Medan', '2007-01-01', 'female', 'Mother'
    , 'student@example.ac.id', '0813', study_programs.id, curricula.id, periods.period_id, 'snbt', employees.id, 1
    , 'active', 0, 0
FROM study_programs
CROSS JOIN generate_series(0, 3) AS cohort
CROSS JOIN generate_series(1, 125) AS n
JOIN curricula ON curricula.study_program_id = study_programs.id
JOIN periods ON periods.ago = cohort * 2
JOIN employees ON employees.employee_number = study_programs.code || '-' || (n % 24 + 1);
CREATE TEMPORARY TABLE cohorts AS
SELECT students.id AS student_id, study_program_id, periods.ago / 2 AS cohort, right(student_number, 4)::integer AS n
FROM students JOIN periods ON periods.period_id = students.entry_period_id;
INSERT INTO users (username, full_name, role, password_hash, student_id, created_at, updated_at)
SELECT students.student_number, students.full_name, 'student', admins.password_hash, students.id, 0, 0
FROM students, (SELECT password_hash FROM users WHERE role = 'admin' LIMIT 1) AS admins;
INSERT INTO access_tokens (id, user_id, created_at, expired_at)
SELECT id, id, 0, 9000000000000000000 FROM users WHERE role = 'student';

-- every semester has 4 classes (A to D) of 40 seats for each course that a cohort needs then. The classes of one
-- course are at different times; some of different courses clash
CREATE TEMPORARY TABLE load_classes AS
SELECT periods.period_id, periods.ago, plan_courses.*, class, (semester - 1) / 2 * 6 + number AS lecturer_number
    , ((semester - 1) / 2 * 6 + number * 3 + class) % 25 AS slot
FROM periods
JOIN plan_courses ON plan_courses.semester % 2 = (periods.ago + 1) % 2
CROSS JOIN generate_series(1, 4) AS class
-- the cohort that takes the course in that semester had started: today it is in semester + ago, at most 7
WHERE plan_courses.semester + periods.ago <= 7;
INSERT INTO classes (period_id, course_id, name, capacity, graded_at, created_at, updated_at)
SELECT period_id, course_id, chr(64 + class), 40, CASE WHEN ago > 0 THEN 0 END, 0, 0 FROM load_classes;
CREATE TEMPORARY TABLE numbered AS
SELECT classes.id AS class_id, load_classes.*, employees.id AS lecturer_id, rooms.id AS room_id
FROM load_classes
JOIN classes ON classes.period_id = load_classes.period_id AND classes.course_id = load_classes.course_id
    AND classes.name = chr(64 + class)
JOIN study_programs ON study_programs.id = load_classes.study_program_id
JOIN employees ON employees.employee_number = study_programs.code || '-' || lecturer_number
JOIN rooms ON rooms.code = employees.employee_number;
INSERT INTO class_lecturers (class_id, lecturer_id, position) SELECT class_id, lecturer_id, 1 FROM numbered;
INSERT INTO class_meetings (class_id, period_id, room_id, weekday, starts_at, ends_at)
SELECT class_id, period_id, room_id, slot / 5 + 1, make_time(7 + slot % 5 * 2, 0, 0), make_time(8 + slot % 5 * 2, 40, 0)
FROM numbered;
INSERT INTO lecturer_schedules (meeting_id, lecturer_id, period_id, weekday, during)
SELECT class_meetings.id, lecturer_id, class_meetings.period_id, weekday, during
FROM class_meetings JOIN class_lecturers USING (class_id);

-- the past: 6 courses in every semester, with a pass in 97 of 100
INSERT INTO study_plans (student_id, period_id, status, maximum_credits, created_at, updated_at)
SELECT student_id, period_id, 'approved', 24, 0, 0
FROM cohorts JOIN periods ON periods.ago BETWEEN 1 AND cohort * 2;
CREATE TEMPORARY TABLE results AS
SELECT study_plans.id AS study_plan_id, numbered.class_id, numbered.course_id, random() AS luck
FROM study_plans
JOIN cohorts USING (student_id)
JOIN periods USING (period_id)
JOIN numbered ON numbered.period_id = study_plans.period_id AND numbered.study_program_id = cohorts.study_program_id
    AND numbered.semester = cohort * 2 + 1 - periods.ago AND numbered.class = n % 4 + 1;
INSERT INTO enrollments (study_plan_id, class_id, course_id, final_score, letter, grade_point, graded_at, created_at)
SELECT study_plan_id, class_id, course_id
    , CASE WHEN luck < 0.03 THEN 45 WHEN luck < 0.6 THEN 72 ELSE 88 END
    , CASE WHEN luck < 0.03 THEN 'D' WHEN luck < 0.6 THEN 'B' ELSE 'A' END
    , CASE WHEN luck < 0.03 THEN 1 WHEN luck < 0.6 THEN 3 ELSE 4 END, 0, 0
FROM results;
UPDATE classes SET enrolled_count = taken.total
FROM (SELECT class_id, count(*) AS total FROM enrollments GROUP BY class_id) AS taken
WHERE taken.class_id = classes.id;
INSERT INTO student_semesters (student_id, period_id, semester_number, status, credits, gpa, total_credits
    , cumulative_gpa, created_at, updated_at)
SELECT study_plans.student_id, study_plans.period_id, cohort * 2 + 1 - ago, 'active', 18
    , round(avg(grade_point), 2), 18 * (cohort * 2 + 1 - ago), round(avg(grade_point), 2), 0, 0
FROM study_plans
JOIN enrollments ON enrollments.study_plan_id = study_plans.id
JOIN cohorts USING (student_id)
JOIN periods USING (period_id)
GROUP BY study_plans.student_id, study_plans.period_id, cohort, ago;
-- everyone paid for this semester
INSERT INTO student_semesters (student_id, period_id, semester_number, status, created_at, updated_at)
SELECT student_id, period_id, cohort * 2 + 1, 'active', 0, 0 FROM cohorts, periods WHERE ago = 0;
COMMIT;
VACUUM ANALYZE;
