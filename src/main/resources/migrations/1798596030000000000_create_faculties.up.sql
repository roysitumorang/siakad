CREATE TABLE faculties (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , code text COLLATE case_insensitive NOT NULL
    , name text COLLATE case_insensitive NOT NULL
    , dean_id uuid REFERENCES employees (id)
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    -- soft deletion: a deleted row leaves every list, but what refers to it stays readable
    , deleted_by uuid REFERENCES users (id)
    , deleted_at bigint
);

CREATE UNIQUE INDEX faculties_code_key ON faculties (code) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX faculties_name_key ON faculties (name) WHERE deleted_at IS NULL;
