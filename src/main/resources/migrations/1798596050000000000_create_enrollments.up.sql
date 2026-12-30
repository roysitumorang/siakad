-- a student in a class, first as a line of the study plan, in the end with the grade
CREATE TABLE enrollments (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , study_plan_id uuid NOT NULL REFERENCES study_plans (id)
    , class_id uuid NOT NULL REFERENCES classes (id)
    -- the course of the class, repeated here for the constraint below
    , course_id uuid NOT NULL REFERENCES courses (id)
    , final_score numeric(5, 2)
    , letter text
    , grade_point numeric(3, 2)
    , graded_at bigint
    , created_at bigint NOT NULL
    , CONSTRAINT enrollments_course_key UNIQUE (study_plan_id, course_id)
    , CONSTRAINT enrollments_grade_check CHECK (num_nulls(final_score, letter, grade_point, graded_at) IN (0, 4))
);

CREATE INDEX enrollments_class_id_idx ON enrollments (class_id);
