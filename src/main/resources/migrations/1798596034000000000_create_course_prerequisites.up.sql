CREATE TABLE course_prerequisites (
    course_id uuid NOT NULL REFERENCES courses (id)
    , prerequisite_id uuid NOT NULL REFERENCES courses (id)
    , PRIMARY KEY (course_id, prerequisite_id)
    , CONSTRAINT course_prerequisites_self_check CHECK (course_id <> prerequisite_id)
);
