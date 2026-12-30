-- the last serial number given out per program and year of entry
CREATE TABLE student_number_counters (
    study_program_id uuid NOT NULL REFERENCES study_programs (id)
    , year integer NOT NULL
    , last_number integer NOT NULL
    , PRIMARY KEY (study_program_id, year)
);
