-- every change of a published grade, and who made it
CREATE TABLE grade_corrections (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , enrollment_id uuid NOT NULL REFERENCES enrollments (id)
    , old_score numeric(5, 2) NOT NULL
    , old_letter text NOT NULL
    , new_score numeric(5, 2) NOT NULL
    , new_letter text NOT NULL
    , reason text NOT NULL
    , created_by uuid NOT NULL REFERENCES users (id)
    , created_at bigint NOT NULL
);

CREATE INDEX grade_corrections_enrollment_id_idx ON grade_corrections (enrollment_id);
