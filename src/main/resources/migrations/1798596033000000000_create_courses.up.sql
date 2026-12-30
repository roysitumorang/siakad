CREATE TABLE courses (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    -- the program that owns the course; null for a course of the whole university, such as Pancasila
    , study_program_id uuid REFERENCES study_programs (id)
    , code text COLLATE case_insensitive NOT NULL
    , name text COLLATE case_insensitive NOT NULL
    , theory_credits integer NOT NULL
    , practice_credits integer NOT NULL
    , credits integer GENERATED ALWAYS AS (theory_credits + practice_credits) STORED
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    -- soft deletion: a deleted row leaves every list, but what refers to it stays readable
    , deleted_by uuid REFERENCES users (id)
    , deleted_at bigint
    , CONSTRAINT courses_credits_check
        CHECK (theory_credits >= 0 AND practice_credits >= 0 AND theory_credits + practice_credits > 0)
);

CREATE UNIQUE INDEX courses_code_key ON courses (code) WHERE deleted_at IS NULL;
