-- the meetings once more for each lecturer, so that PostgreSQL refuses a lecturer in two places at once
CREATE TABLE lecturer_schedules (
    meeting_id uuid NOT NULL REFERENCES class_meetings (id) ON DELETE CASCADE
    , lecturer_id uuid NOT NULL REFERENCES lecturers (employee_id)
    , period_id uuid NOT NULL REFERENCES academic_periods (id)
    , weekday integer NOT NULL
    , during int4range NOT NULL
    , PRIMARY KEY (meeting_id, lecturer_id)
    , CONSTRAINT lecturer_schedules_overlap
        EXCLUDE USING gist (period_id WITH =, lecturer_id WITH =, weekday WITH =, during WITH &&)
);
