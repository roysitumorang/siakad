CREATE TABLE classes (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , period_id uuid NOT NULL REFERENCES academic_periods (id)
    , course_id uuid NOT NULL REFERENCES courses (id)
    , name text COLLATE case_insensitive NOT NULL
    , capacity integer NOT NULL
    , enrolled_count integer NOT NULL DEFAULT 0
    , graded_at bigint
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT classes_name_key UNIQUE (period_id, course_id, name)
    -- the last seat goes to one student, also when a thousand ask at once
    , CONSTRAINT classes_seats_check CHECK (enrolled_count BETWEEN 0 AND capacity)
);

CREATE INDEX classes_course_id_idx ON classes (course_id);
