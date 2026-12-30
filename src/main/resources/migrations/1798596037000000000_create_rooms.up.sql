CREATE TABLE rooms (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , code text COLLATE case_insensitive NOT NULL
    , building text COLLATE case_insensitive NOT NULL
    , capacity integer NOT NULL
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    -- soft deletion: a deleted row leaves every list, but what refers to it stays readable
    , deleted_by uuid REFERENCES users (id)
    , deleted_at bigint
    , CONSTRAINT rooms_capacity_check CHECK (capacity > 0)
);

CREATE UNIQUE INDEX rooms_code_key ON rooms (code) WHERE deleted_at IS NULL;
