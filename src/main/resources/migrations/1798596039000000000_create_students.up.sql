CREATE TABLE students (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    -- NIM: year of entry, code of the program, serial number
    , student_number text NOT NULL
    , full_name text COLLATE case_insensitive NOT NULL
    , national_id_number text NOT NULL
    , birth_place text NOT NULL
    , birth_date date NOT NULL
    , gender text NOT NULL
    -- PDDikti asks for it, to tell people with the same name apart
    , mother_name text NOT NULL
    , email text NOT NULL
    , phone text NOT NULL
    , address text
    , study_program_id uuid NOT NULL REFERENCES study_programs (id)
    , curriculum_id uuid NOT NULL REFERENCES curricula (id)
    , entry_period_id uuid NOT NULL REFERENCES academic_periods (id)
    , entry_path text NOT NULL
    -- the lecturer who approves the study plans (dosen PA)
    , advisor_id uuid REFERENCES lecturers (employee_id)
    -- the level of tuition (UKT)
    , tuition_group integer NOT NULL
    , status text NOT NULL
    , left_on date
    , leaving_reason text
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT students_student_number_key UNIQUE (student_number)
    , CONSTRAINT students_gender_check CHECK (gender IN ('male', 'female'))
    , CONSTRAINT students_entry_path_check CHECK (entry_path IN ('snbp', 'snbt', 'independent', 'transfer'))
    , CONSTRAINT students_status_check CHECK (status IN ('active', 'graduated', 'dropped_out', 'resigned'))
    , CONSTRAINT students_left_on_check CHECK ((status = 'active') = (left_on IS NULL))
);

-- nobody studies the same program twice at the same time
CREATE UNIQUE INDEX students_national_id_number_key ON students (national_id_number, study_program_id)
    WHERE status = 'active';
CREATE INDEX students_study_program_id_idx ON students (study_program_id, status);
CREATE INDEX students_advisor_id_idx ON students (advisor_id);

ALTER TABLE users ADD CONSTRAINT users_student_id_fkey FOREIGN KEY (student_id) REFERENCES students (id);
