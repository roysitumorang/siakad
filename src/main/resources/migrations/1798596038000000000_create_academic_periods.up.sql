-- a semester: 20271 is the odd one of 2027/2028, 20272 the even one, 20273 the short one between two years
CREATE TABLE academic_periods (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , year integer NOT NULL
    , term text NOT NULL
    , code text GENERATED ALWAYS AS (
        year::text || CASE term WHEN 'odd' THEN '1' WHEN 'even' THEN '2' ELSE '3' END
    ) STORED
    , starts_on date NOT NULL
    , ends_on date NOT NULL
    -- when students put together their study plans (KRS)
    , plan_starts_on date NOT NULL
    , plan_ends_on date NOT NULL
    -- the last day on which lecturers publish grades
    , grading_ends_on date NOT NULL
    , closed_at bigint
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT academic_periods_term_check CHECK (term IN ('odd', 'even', 'short'))
    , CONSTRAINT academic_periods_term_key UNIQUE (year, term)
    , CONSTRAINT academic_periods_dates_check CHECK (
        starts_on < ends_on AND plan_starts_on <= plan_ends_on AND plan_ends_on <= ends_on AND grading_ends_on >= starts_on
    )
    , CONSTRAINT academic_periods_overlap EXCLUDE USING gist (daterange(starts_on, ends_on, '[]') WITH &&)
);
