CREATE TABLE class_lecturers (
    class_id uuid NOT NULL REFERENCES classes (id) ON DELETE CASCADE
    , lecturer_id uuid NOT NULL REFERENCES lecturers (employee_id)
    -- 1 is the coordinator
    , position integer NOT NULL
    , PRIMARY KEY (class_id, lecturer_id)
);

CREATE INDEX class_lecturers_lecturer_id_idx ON class_lecturers (lecturer_id);
