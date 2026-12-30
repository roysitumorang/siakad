-- what the final score of a class is made of
CREATE TABLE assessments (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , class_id uuid NOT NULL REFERENCES classes (id)
    , name text COLLATE case_insensitive NOT NULL
    , kind text NOT NULL
    -- percent; those of a class are 100 together
    , weight integer NOT NULL
    , position integer NOT NULL
    , CONSTRAINT assessments_name_key UNIQUE (class_id, name)
    , CONSTRAINT assessments_kind_check CHECK (kind IN ('coursework', 'midterm_exam', 'final_exam'))
    , CONSTRAINT assessments_weight_check CHECK (weight BETWEEN 1 AND 100)
);
