CREATE TABLE graduations (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , student_id uuid NOT NULL REFERENCES students (id)
    , thesis_title text NOT NULL
    , status text NOT NULL
    , note text
    -- filled in at the approval, so that they never change with a later correction
    , total_credits integer
    , cumulative_gpa numeric(3, 2)
    , predicate text
    -- the number of the diploma (ijazah)
    , diploma_number text
    , graduated_on date
    , decided_by uuid REFERENCES users (id)
    , decided_at bigint
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT graduations_status_check CHECK (status IN ('requested', 'approved', 'rejected'))
    , CONSTRAINT graduations_predicate_check
        CHECK (predicate IN ('none', 'satisfactory', 'very_satisfactory', 'cum_laude'))
    , CONSTRAINT graduations_diploma_number_key UNIQUE (diploma_number)
    , CONSTRAINT graduations_approved_check CHECK (
        status <> 'approved' OR num_nulls(total_credits, cumulative_gpa, predicate, diploma_number, graduated_on) = 0
    )
);

CREATE UNIQUE INDEX graduations_student_key ON graduations (student_id) WHERE status <> 'rejected';
