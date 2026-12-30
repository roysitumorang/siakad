package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.StudyPlan;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables study_plans and enrollments, and the seats of classes. */
public final class StudyPlanRepository {
    private static final String COLUMNS = """
            study_plans.id, study_plans.student_id, students.student_number, students.full_name AS student_name
            , students.advisor_id, study_plans.period_id, academic_periods.code AS period_code, study_plans.status
            , study_plans.maximum_credits, study_plans.note, study_plans.decided_by, study_plans.decided_at
            , study_plans.created_at, study_plans.updated_at
            , (
                SELECT coalesce(sum(courses.credits), 0)::integer
                FROM enrollments
                JOIN courses ON courses.id = enrollments.course_id
                WHERE enrollments.study_plan_id = study_plans.id
            ) AS credits""";
    private static final String JOINS = """
            JOIN students ON students.id = study_plans.student_id
            JOIN academic_periods ON academic_periods.id = study_plans.period_id""";
    private static final PageQuery PAGE = new PageQuery("study_plans", COLUMNS, JOINS, "study_plans.id DESC");

    public Page<StudyPlan> findPlans(SqlSession session, StudyPlan.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .addIfPresent("study_plans.period_id = ?", filter.periodId())
                .addIfPresent("study_plans.status = ?", filter.status())
                .addIfPresent("study_plans.student_id = ?", filter.studentId())
                .addIfPresent(
                        "study_plans.student_id IN (SELECT id FROM students WHERE advisor_id = ?)", filter.advisorId());
        return PAGE.find(session, conditions, page, StudyPlanRepository::map);
    }

    /** With its classes. */
    public Optional<StudyPlan> findPlan(SqlSession session, UUID id) {
        return findPlanOnly(session, id).map(plan -> plan.withEnrollments(findEnrollments(session, id)));
    }

    /** Without its classes, for who only looks at the student, the status and the credits. */
    public Optional<StudyPlan> findPlanOnly(SqlSession session, UUID id) {
        return session.findOne(
                StudyPlanRepository::map,
                "SELECT " + COLUMNS + " FROM study_plans " + JOINS + " WHERE study_plans.id = $1",
                id);
    }

    public Optional<StudyPlan> findPlanOf(SqlSession session, UUID studentId, UUID periodId) {
        return session.findOne(
                StudyPlanRepository::map,
                "SELECT " + COLUMNS + " FROM study_plans " + JOINS
                        + " WHERE study_plans.student_id = $1 AND study_plans.period_id = $2",
                studentId, periodId);
    }

    /** One change of a plan at a time, so that the credits and the timetable are checked against what is there. */
    public boolean lockPlan(SqlSession session, UUID id) {
        return session.findOne(row -> true, "SELECT id FROM study_plans WHERE id = $1 FOR UPDATE", id).isPresent();
    }

    public UUID insert(
            SqlSession session, UUID studentId, UUID periodId, int maximumCredits, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO study_plans (
                    student_id, period_id, status, maximum_credits, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, 'draft', $3, $4, $5, $4, $5)
                RETURNING id""",
                studentId, periodId, maximumCredits, createdBy, now);
    }

    public void updateMaximumCredits(SqlSession session, UUID id, int maximumCredits) {
        session.execute("UPDATE study_plans SET maximum_credits = $1 WHERE id = $2", maximumCredits, id);
    }

    public void submit(SqlSession session, UUID id, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE study_plans SET status = 'submitted', note = NULL, updated_by = $1, updated_at = $2
                WHERE id = $3""",
                updatedBy, now, id);
    }

    public void decide(SqlSession session, UUID id, StudyPlan.Status status, String note, UUID decidedBy, Instant now) {
        session.execute(
                """
                UPDATE study_plans SET
                    status = $1, note = $2, decided_by = $3, decided_at = $4, updated_by = $3, updated_at = $4
                WHERE id = $5""",
                status, note, decidedBy, now, id);
    }

    /** True when a class of the plan has published grades. Holds the classes, so that none gets them meanwhile. */
    public boolean hasGradedClass(SqlSession session, UUID planId) {
        return session.findAll(
                row -> row.time("graded_at") != null,
                """
                SELECT classes.graded_at
                FROM enrollments
                JOIN classes ON classes.id = enrollments.class_id
                WHERE enrollments.study_plan_id = $1
                ORDER BY classes.id
                FOR SHARE OF classes""",
                planId).contains(true);
    }

    // the classes of a plan

    public List<StudyPlan.Enrollment> findEnrollments(SqlSession session, UUID planId) {
        return session.findAll(
                StudyPlanRepository::mapEnrollment,
                ENROLLMENTS + "WHERE enrollments.study_plan_id = $1 ORDER BY courses.code", planId);
    }

    public Optional<StudyPlan.Enrollment> findEnrollment(SqlSession session, UUID id) {
        return session.findOne(StudyPlanRepository::mapEnrollment, ENROLLMENTS + "WHERE enrollments.id = $1", id);
    }

    private static final String ENROLLMENTS = """
            SELECT enrollments.id, enrollments.study_plan_id, enrollments.class_id, enrollments.course_id
                , courses.code AS course_code, courses.name AS course_name, classes.name AS class_name, courses.credits
                , enrollments.final_score, enrollments.letter, enrollments.grade_point
            FROM enrollments
            JOIN classes ON classes.id = enrollments.class_id
            JOIN courses ON courses.id = enrollments.course_id
            """;

    public UUID insertEnrollment(SqlSession session, UUID planId, UUID classId, UUID courseId, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO enrollments (study_plan_id, class_id, course_id, created_at) VALUES ($1, $2, $3, $4)
                RETURNING id""",
                planId, classId, courseId, now);
    }

    public void deleteEnrollment(SqlSession session, UUID id) {
        session.execute("DELETE FROM enrollments WHERE id = $1", id);
    }

    /** True when the student was marked or scored in the class already. */
    public boolean isInUse(SqlSession session, UUID enrollmentId) {
        return session.findExactlyOne(
                row -> row.flag("used"),
                """
                SELECT EXISTS (SELECT 1 FROM student_attendances WHERE enrollment_id = $1)
                    OR EXISTS (SELECT 1 FROM scores WHERE enrollment_id = $1) AS used""",
                enrollmentId);
    }

    /**
     * KRS-05: takes a seat, or gives one back with -1. The check of the table refuses the seat after the last. It locks
     * the row of the class, and everyone who wants the same class waits for it: do as little as possible after it.
     */
    public void addSeats(SqlSession session, UUID classId, int seats) {
        session.execute("UPDATE classes SET enrolled_count = enrolled_count + $1 WHERE id = $2", seats, classId);
    }

    /**
     * KRS-04: the class of the plan that meets at the same time as {@code classId}, such as "IF101 A". MATERIALIZED
     * makes PostgreSQL read these few meetings first. Without it, it looked through every meeting of all semesters at
     * that hour: 3 ms, while everyone else who wanted the class waited (docs/LOAD_TEST.md).
     */
    public Optional<String> findClash(SqlSession session, UUID planId, UUID classId) {
        return session.findOne(
                row -> row.text("name"),
                """
                WITH taken AS MATERIALIZED (
                    SELECT enrollments.class_id, class_meetings.weekday, class_meetings.during
                    FROM enrollments
                    JOIN class_meetings ON class_meetings.class_id = enrollments.class_id
                    WHERE enrollments.study_plan_id = $1 AND enrollments.class_id <> $2
                ), wanted AS MATERIALIZED (
                    SELECT weekday, during FROM class_meetings WHERE class_id = $2
                )
                SELECT courses.code || ' ' || classes.name AS name
                FROM taken
                JOIN wanted ON wanted.weekday = taken.weekday AND wanted.during && taken.during
                JOIN classes ON classes.id = taken.class_id
                JOIN courses ON courses.id = classes.course_id
                LIMIT 1""",
                planId, classId);
    }

    public boolean isInCurriculum(SqlSession session, UUID studentId, UUID courseId) {
        return session.findOne(
                row -> true,
                """
                SELECT students.id
                FROM students
                JOIN curriculum_courses ON curriculum_courses.curriculum_id = students.curriculum_id
                WHERE students.id = $1 AND curriculum_courses.course_id = $2""",
                studentId, courseId).isPresent();
    }

    private static StudyPlan map(ResultRow row) {
        return new StudyPlan(
                row.uuid("id"),
                row.uuid("student_id"),
                row.text("student_number"),
                row.text("student_name"),
                row.uuid("advisor_id"),
                row.uuid("period_id"),
                row.text("period_code"),
                row.choice("status", StudyPlan.Status.class),
                row.integer("maximum_credits"),
                row.integer("credits"),
                row.text("note"),
                row.uuid("decided_by"),
                row.time("decided_at"),
                null,
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static StudyPlan.Enrollment mapEnrollment(ResultRow row) {
        return new StudyPlan.Enrollment(
                row.uuid("id"),
                row.uuid("study_plan_id"),
                row.uuid("class_id"),
                row.uuid("course_id"),
                row.text("course_code"),
                row.text("course_name"),
                row.text("class_name"),
                row.integer("credits"),
                row.decimal("final_score"),
                row.text("letter"),
                row.decimal("grade_point"));
    }
}
