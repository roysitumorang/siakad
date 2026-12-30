CREATE TABLE scores (
    assessment_id uuid NOT NULL REFERENCES assessments (id)
    , enrollment_id uuid NOT NULL REFERENCES enrollments (id)
    , score numeric(5, 2) NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , PRIMARY KEY (assessment_id, enrollment_id)
    , CONSTRAINT scores_score_check CHECK (score BETWEEN 0 AND 100)
);

CREATE INDEX scores_enrollment_id_idx ON scores (enrollment_id);
