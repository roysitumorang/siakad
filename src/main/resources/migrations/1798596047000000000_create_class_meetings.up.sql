-- the weekly timetable
CREATE TABLE class_meetings (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , class_id uuid NOT NULL REFERENCES classes (id) ON DELETE CASCADE
    -- the period of the class, repeated here for the constraint below
    , period_id uuid NOT NULL REFERENCES academic_periods (id)
    -- null for a meeting online
    , room_id uuid REFERENCES rooms (id)
    -- 1 is Monday
    , weekday integer NOT NULL
    , starts_at time NOT NULL
    , ends_at time NOT NULL
    -- minutes since midnight, because PostgreSQL has no range of times
    , during int4range NOT NULL GENERATED ALWAYS AS (
        int4range((extract(epoch FROM starts_at) / 60)::integer, (extract(epoch FROM ends_at) / 60)::integer)
    ) STORED
    , CONSTRAINT class_meetings_weekday_check CHECK (weekday BETWEEN 1 AND 7)
    , CONSTRAINT class_meetings_times_check CHECK (starts_at < ends_at)
    -- a room has one class at a time
    , CONSTRAINT class_meetings_room_overlap
        EXCLUDE USING gist (period_id WITH =, room_id WITH =, weekday WITH =, during WITH &&)
);

CREATE INDEX class_meetings_class_id_idx ON class_meetings (class_id);
