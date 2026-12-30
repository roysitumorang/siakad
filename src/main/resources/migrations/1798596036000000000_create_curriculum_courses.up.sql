CREATE TABLE curriculum_courses (
    curriculum_id uuid NOT NULL REFERENCES curricula (id)
    , course_id uuid NOT NULL REFERENCES courses (id)
    -- the semester in which it is planned
    , semester integer NOT NULL
    , is_required boolean NOT NULL
    , PRIMARY KEY (curriculum_id, course_id)
);

CREATE INDEX curriculum_courses_course_id_idx ON curriculum_courses (course_id);
