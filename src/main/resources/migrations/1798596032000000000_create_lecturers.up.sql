-- what a university needs to know about an employee who teaches
CREATE TABLE lecturers (
    employee_id uuid NOT NULL PRIMARY KEY REFERENCES employees (id)
    -- the home base
    , study_program_id uuid NOT NULL REFERENCES study_programs (id)
    -- the national number of lecturers; it took the place of the NIDN, which older documents still show
    , nuptk text
    , nidn text
    , lecturer_type text NOT NULL
    , academic_rank text NOT NULL
    , highest_degree text NOT NULL
    -- serdos
    , certificate_number text
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT lecturers_nuptk_key UNIQUE (nuptk)
    , CONSTRAINT lecturers_nidn_key UNIQUE (nidn)
    , CONSTRAINT lecturers_lecturer_type_check CHECK (lecturer_type IN ('permanent', 'non_permanent'))
    , CONSTRAINT lecturers_academic_rank_check
        CHECK (academic_rank IN ('none', 'asisten_ahli', 'lektor', 'lektor_kepala', 'profesor'))
    , CONSTRAINT lecturers_highest_degree_check CHECK (highest_degree IN ('s2', 's3', 'specialist'))
);
