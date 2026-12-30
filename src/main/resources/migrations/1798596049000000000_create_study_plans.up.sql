-- KRS: what a student takes in a semester
CREATE TABLE study_plans (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , student_id uuid NOT NULL REFERENCES students (id)
    , period_id uuid NOT NULL REFERENCES academic_periods (id)
    , status text NOT NULL
    , maximum_credits integer NOT NULL
    -- why the advisor sent it back
    , note text
    , decided_by uuid REFERENCES users (id)
    , decided_at bigint
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT study_plans_period_key UNIQUE (student_id, period_id)
    , CONSTRAINT study_plans_status_check CHECK (status IN ('draft', 'submitted', 'approved'))
);

CREATE INDEX study_plans_period_id_idx ON study_plans (period_id, status);
