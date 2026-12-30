CREATE TABLE study_programs (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , faculty_id uuid NOT NULL REFERENCES faculties (id)
    -- digits: they are part of every student number
    , code text NOT NULL
    , name text COLLATE case_insensitive NOT NULL
    , degree text NOT NULL
    , head_id uuid REFERENCES employees (id)
    -- what a student needs to graduate
    , required_credits integer NOT NULL
    , minimum_gpa numeric(3, 2) NOT NULL
    , normal_semesters integer NOT NULL
    , accreditation text NOT NULL
    , accreditation_expires_on date
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    -- soft deletion: a deleted row leaves every list, but what refers to it stays readable
    , deleted_by uuid REFERENCES users (id)
    , deleted_at bigint
    , CONSTRAINT study_programs_degree_check CHECK (degree IN ('d3', 'd4', 's1', 's2', 's3', 'profession'))
    , CONSTRAINT study_programs_accreditation_check
        CHECK (accreditation IN ('none', 'provisional', 'accredited', 'excellent'))
);

CREATE UNIQUE INDEX study_programs_code_key ON study_programs (code) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX study_programs_name_key ON study_programs (degree, name) WHERE deleted_at IS NULL;
