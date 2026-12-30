-- UKT: what a semester costs, by program, year of entry and group
CREATE TABLE tuition_rates (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , study_program_id uuid NOT NULL REFERENCES study_programs (id)
    , entry_year integer NOT NULL
    , tuition_group integer NOT NULL
    , amount bigint NOT NULL
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT tuition_rates_group_key UNIQUE (study_program_id, entry_year, tuition_group)
    , CONSTRAINT tuition_rates_amount_check CHECK (amount >= 0)
);
