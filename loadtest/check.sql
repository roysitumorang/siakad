-- After a load test: every number must be 0 (see docs/LOAD_TEST.md)
SELECT (
        SELECT count(*) FROM classes
        WHERE enrolled_count <> (SELECT count(*) FROM enrollments WHERE class_id = classes.id)
    ) AS wrong_seat_counts
    , (SELECT count(*) FROM classes WHERE enrolled_count > capacity) AS overfull_classes
    , (
        SELECT count(*) FROM (
            SELECT study_plan_id
            FROM enrollments
            JOIN courses ON courses.id = enrollments.course_id
            JOIN study_plans ON study_plans.id = enrollments.study_plan_id
            WHERE enrollments.graded_at IS NULL
            GROUP BY study_plan_id, maximum_credits
            HAVING sum(credits) > maximum_credits
        ) AS plans
    ) AS plans_over_the_limit
    , (
        SELECT count(*)
        FROM enrollments AS one
        JOIN enrollments AS other ON other.study_plan_id = one.study_plan_id AND other.id > one.id
        JOIN class_meetings AS first ON first.class_id = one.class_id
        JOIN class_meetings AS second ON second.class_id = other.class_id
            AND second.weekday = first.weekday AND second.during && first.during
        WHERE one.graded_at IS NULL
    ) AS clashes;
