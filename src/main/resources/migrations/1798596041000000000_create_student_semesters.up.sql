-- one student in one semester: what PDDikti calls AKM. The averages are kept up to date by the event class.graded
CREATE TABLE student_semesters (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , student_id uuid NOT NULL REFERENCES students (id)
    , period_id uuid NOT NULL REFERENCES academic_periods (id)
    , semester_number integer NOT NULL
    , status text NOT NULL
    , reason text
    , credits integer NOT NULL DEFAULT 0
    -- IPS; null until a course is graded
    , gpa numeric(3, 2)
    -- credits passed until the end of this semester
    , total_credits integer NOT NULL DEFAULT 0
    -- IPK
    , cumulative_gpa numeric(3, 2)
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT student_semesters_period_key UNIQUE (student_id, period_id)
    , CONSTRAINT student_semesters_status_check CHECK (status IN ('active', 'on_leave', 'inactive'))
);

CREATE INDEX student_semesters_period_id_idx ON student_semesters (period_id, status);
