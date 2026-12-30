-- one row: the university and its rules
CREATE TABLE settings (
    id integer NOT NULL PRIMARY KEY DEFAULT 1
    , university_name text NOT NULL
    , address text
    , phone text
    , first_year_credits integer NOT NULL
    , short_term_credits integer NOT NULL
    , minimum_attendance_percent integer NOT NULL
    , passing_grade_point numeric(3, 2) NOT NULL
    , maximum_leave_semesters integer NOT NULL
    , reminder_days integer NOT NULL
    , annual_leave_days integer NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT settings_id_check CHECK (id = 1)
);

INSERT INTO settings (
    university_name, first_year_credits, short_term_credits, minimum_attendance_percent, passing_grade_point
    , maximum_leave_semesters, reminder_days, annual_leave_days, updated_at
) VALUES ('Siakad', 20, 9, 75, 2.00, 2, 30, 12, 0);
