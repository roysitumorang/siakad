CREATE TABLE student_attendances (
    session_id uuid NOT NULL REFERENCES class_sessions (id)
    , enrollment_id uuid NOT NULL REFERENCES enrollments (id)
    , status text NOT NULL
    , PRIMARY KEY (session_id, enrollment_id)
    , CONSTRAINT student_attendances_status_check CHECK (status IN ('present', 'sick', 'excused', 'absent'))
);

CREATE INDEX student_attendances_enrollment_id_idx ON student_attendances (enrollment_id);
