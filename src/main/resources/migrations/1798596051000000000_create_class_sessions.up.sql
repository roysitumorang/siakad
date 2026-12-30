-- a meeting that took place, with what was taught
CREATE TABLE class_sessions (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , class_id uuid NOT NULL REFERENCES classes (id)
    , number integer NOT NULL
    , held_on date NOT NULL
    , lecturer_id uuid NOT NULL REFERENCES lecturers (employee_id)
    , topic text NOT NULL
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT class_sessions_number_key UNIQUE (class_id, number)
);

-- the payroll counts the sessions of a month
CREATE INDEX class_sessions_held_on_idx ON class_sessions (held_on, lecturer_id);
