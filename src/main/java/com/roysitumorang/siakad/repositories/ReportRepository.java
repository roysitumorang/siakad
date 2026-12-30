package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Report;
import java.util.List;
import java.util.UUID;

/** Counts and sums over the other tables. */
public final class ReportRepository {
    public List<Report.StudentCount> countStudents(SqlSession session) {
        return session.findAll(
                row -> new Report.StudentCount(
                        row.uuid("id"),
                        row.text("name"),
                        row.number("active"),
                        row.number("graduated"),
                        row.number("dropped_out"),
                        row.number("resigned")),
                """
                SELECT study_programs.id, study_programs.name
                    , count(*) FILTER (WHERE students.status = 'active') AS active
                    , count(*) FILTER (WHERE students.status = 'graduated') AS graduated
                    , count(*) FILTER (WHERE students.status = 'dropped_out') AS dropped_out
                    , count(*) FILTER (WHERE students.status = 'resigned') AS resigned
                FROM study_programs
                LEFT JOIN students ON students.study_program_id = study_programs.id
                WHERE study_programs.deleted_at IS NULL OR students.id IS NOT NULL
                GROUP BY study_programs.id
                ORDER BY study_programs.name, study_programs.id""");
    }

    public List<Report.Tuition> sumTuition(SqlSession session, UUID periodId) {
        return session.findAll(
                row -> new Report.Tuition(
                        row.uuid("id"),
                        row.text("name"),
                        row.number("invoice_count"),
                        row.number("billed"),
                        row.number("discounts"),
                        row.number("paid"),
                        row.number("billed") - row.number("discounts") - row.number("paid")),
                """
                SELECT study_programs.id, study_programs.name, count(*) AS invoice_count
                    , sum(invoices.amount)::bigint AS billed, sum(invoices.discount)::bigint AS discounts
                    , sum(invoices.paid_amount)::bigint AS paid
                FROM invoices
                JOIN students ON students.id = invoices.student_id
                JOIN study_programs ON study_programs.id = students.study_program_id
                WHERE invoices.period_id = $1 AND invoices.status <> 'cancelled'
                GROUP BY study_programs.id
                ORDER BY study_programs.name, study_programs.id""",
                periodId);
    }

    public List<Report.TeachingLoad> sumTeachingLoads(SqlSession session, UUID periodId) {
        return session.findAll(
                row -> new Report.TeachingLoad(
                        row.uuid("id"),
                        row.text("full_name"),
                        row.number("class_count"),
                        row.decimal("credits"),
                        row.number("session_count")),
                """
                WITH shares AS (
                    SELECT class_lecturers.lecturer_id, classes.id AS class_id
                        , courses.credits::numeric / count(*) OVER (PARTITION BY classes.id) AS credits
                    FROM classes
                    JOIN courses ON courses.id = classes.course_id
                    JOIN class_lecturers ON class_lecturers.class_id = classes.id
                    WHERE classes.period_id = $1
                )
                SELECT employees.id, employees.full_name, count(*) AS class_count, round(sum(shares.credits), 2) AS credits
                    , (
                        SELECT count(*)
                        FROM class_sessions
                        JOIN classes ON classes.id = class_sessions.class_id
                        WHERE classes.period_id = $1 AND class_sessions.lecturer_id = employees.id
                    ) AS session_count
                FROM shares
                JOIN employees ON employees.id = shares.lecturer_id
                GROUP BY employees.id
                ORDER BY employees.full_name, employees.id""",
                periodId);
    }

    public List<Report.GradeCount> countGrades(SqlSession session, UUID periodId, UUID courseId) {
        SqlConditions conditions = new SqlConditions()
                .add("classes.period_id = ?", periodId)
                .add("enrollments.graded_at IS NOT NULL")
                .addIfPresent("classes.course_id = ?", courseId);
        return session.findAll(
                row -> new Report.GradeCount(row.text("letter"), row.number("total")),
                """
                SELECT enrollments.letter, count(*) AS total
                FROM enrollments
                JOIN classes ON classes.id = enrollments.class_id
                """ + conditions.where() + """
                 GROUP BY enrollments.letter
                ORDER BY max(enrollments.grade_point) DESC""",
                conditions.parameters());
    }
}
