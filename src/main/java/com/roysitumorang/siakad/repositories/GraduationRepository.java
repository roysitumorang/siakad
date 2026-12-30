package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Graduation;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Table graduations, and what a student has to have for one. */
public final class GraduationRepository {
    private static final String COLUMNS = """
            graduations.id, graduations.student_id, students.student_number, students.full_name AS student_name
            , study_programs.name AS study_program_name, graduations.thesis_title, graduations.status
            , graduations.note, graduations.total_credits, graduations.cumulative_gpa, graduations.predicate
            , graduations.diploma_number, graduations.graduated_on, graduations.decided_by, graduations.decided_at
            , graduations.created_at, graduations.updated_at""";
    private static final String JOINS = """
            JOIN students ON students.id = graduations.student_id
            JOIN study_programs ON study_programs.id = students.study_program_id""";
    private static final PageQuery PAGE = new PageQuery("graduations", COLUMNS, JOINS, "graduations.id DESC");

    public Page<Graduation> findGraduations(SqlSession session, Graduation.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .addIfPresent("graduations.status = ?", filter.status())
                .addIfPresent("graduations.student_id = ?", filter.studentId());
        return PAGE.find(session, conditions, page, GraduationRepository::map);
    }

    public Optional<Graduation> findGraduation(SqlSession session, UUID id) {
        return session.findOne(
                GraduationRepository::map,
                "SELECT " + COLUMNS + " FROM graduations " + JOINS + " WHERE graduations.id = $1",
                id);
    }

    public Optional<Graduation> lockGraduation(SqlSession session, UUID id) {
        return session.findOne(
                GraduationRepository::map,
                "SELECT " + COLUMNS + " FROM graduations " + JOINS + " WHERE graduations.id = $1 FOR UPDATE OF graduations",
                id);
    }

    public UUID insert(SqlSession session, UUID studentId, String thesisTitle, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO graduations (student_id, thesis_title, status, created_by, created_at, updated_by, updated_at)
                VALUES ($1, $2, 'requested', $3, $4, $3, $4)
                RETURNING id""",
                studentId, thesisTitle, createdBy, now);
    }

    public void approve(
            SqlSession session,
            UUID id,
            Graduation.Approval approval,
            Graduation.Eligibility eligibility,
            Graduation.Predicate predicate,
            UUID decidedBy,
            Instant now) {
        session.execute(
                """
                UPDATE graduations SET
                    status = 'approved', total_credits = $1, cumulative_gpa = $2, predicate = $3, diploma_number = $4
                    , graduated_on = $5, decided_by = $6, decided_at = $7, updated_by = $6, updated_at = $7
                WHERE id = $8""",
                eligibility.totalCredits(), eligibility.cumulativeGpa(), predicate, approval.diplomaNumber(),
                approval.graduatedOn(), decidedBy, now, id);
    }

    public void reject(SqlSession session, UUID id, String note, UUID decidedBy, Instant now) {
        session.execute(
                """
                UPDATE graduations SET
                    status = 'rejected', note = $1, decided_by = $2, decided_at = $3, updated_by = $2, updated_at = $3
                WHERE id = $4""",
                note, decidedBy, now, id);
    }

    /** True when a class of an approved study plan still waits for its grade. */
    public boolean hasUngradedClass(SqlSession session, UUID studentId) {
        return session.findOne(
                row -> true,
                """
                SELECT enrollments.id
                FROM enrollments
                JOIN study_plans ON study_plans.id = enrollments.study_plan_id
                WHERE study_plans.student_id = $1 AND study_plans.status = 'approved' AND enrollments.graded_at IS NULL
                LIMIT 1""",
                studentId).isPresent();
    }

    private static Graduation map(ResultRow row) {
        return new Graduation(
                row.uuid("id"),
                row.uuid("student_id"),
                row.text("student_number"),
                row.text("student_name"),
                row.text("study_program_name"),
                row.text("thesis_title"),
                row.choice("status", Graduation.Status.class),
                row.text("note"),
                row.optionalInteger("total_credits"),
                row.decimal("cumulative_gpa"),
                row.choice("predicate", Graduation.Predicate.class),
                row.text("diploma_number"),
                row.date("graduated_on"),
                row.uuid("decided_by"),
                row.time("decided_at"),
                row.time("created_at"),
                row.time("updated_at"));
    }
}
