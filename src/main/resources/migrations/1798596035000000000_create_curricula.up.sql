CREATE TABLE curricula (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , study_program_id uuid NOT NULL REFERENCES study_programs (id)
    , name text COLLATE case_insensitive NOT NULL
    , start_year integer NOT NULL
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    -- soft deletion: a deleted row leaves every list, but what refers to it stays readable
    , deleted_by uuid REFERENCES users (id)
    , deleted_at bigint
);

CREATE UNIQUE INDEX curricula_name_key ON curricula (study_program_id, name) WHERE deleted_at IS NULL;
