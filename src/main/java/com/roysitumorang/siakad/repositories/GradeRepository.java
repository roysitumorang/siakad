package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Assessment;
import com.roysitumorang.siakad.models.GradeScale;
import com.roysitumorang.siakad.models.StudyPlan;
import com.roysitumorang.siakad.models.Transcript;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables assessments, scores and grade_corrections, and the grades in enrollments. */
public final class GradeRepository {
    /** A student of a class, with the published grade or nulls. */
    public record Member(
            UUID enrollmentId,
            UUID studentId,
            String studentNumber,
            String studentName,
            int attendedSessions,
            BigDecimal finalScore,
            String letter,
            BigDecimal gradePoint) {
    }

    public record Score(UUID assessmentId, UUID enrollmentId, BigDecimal score) {
    }

    public List<Assessment> findAssessments(SqlSession session, UUID classId) {
        return session.findAll(
                GradeRepository::mapAssessment,
                "SELECT id, class_id, name, kind, weight FROM assessments WHERE class_id = $1 ORDER BY position",
                classId);
    }

    public Optional<Assessment> findAssessment(SqlSession session, UUID id) {
        return session.findOne(
                GradeRepository::mapAssessment, "SELECT id, class_id, name, kind, weight FROM assessments WHERE id = $1", id);
    }

    public void replaceAssessments(SqlSession session, UUID classId, List<Assessment.Input> assessments) {
        session.execute("DELETE FROM assessments WHERE class_id = $1", classId);
        int position = 1;
        for (Assessment.Input assessment : assessments) {
            session.execute(
                    "INSERT INTO assessments (class_id, name, kind, weight, position) VALUES ($1, $2, $3, $4, $5)",
                    classId, assessment.name(), assessment.kind(), assessment.weight(), position++);
        }
    }

    /** The students of a class whose study plan is approved, by student number. */
    public List<Member> findMembers(SqlSession session, UUID classId) {
        return session.findAll(
                row -> new Member(
                        row.uuid("id"),
                        row.uuid("student_id"),
                        row.text("student_number"),
                        row.text("full_name"),
                        row.integer("attended_sessions"),
                        row.decimal("final_score"),
                        row.text("letter"),
                        row.decimal("grade_point")),
                """
                SELECT enrollments.id, students.id AS student_id, students.student_number, students.full_name
                    , enrollments.final_score, enrollments.letter, enrollments.grade_point
                    , (
                        SELECT count(*)::integer
                        FROM student_attendances
                        WHERE enrollment_id = enrollments.id AND student_attendances.status <> 'absent'
                    ) AS attended_sessions
                FROM enrollments
                JOIN study_plans ON study_plans.id = enrollments.study_plan_id
                JOIN students ON students.id = study_plans.student_id
                WHERE enrollments.class_id = $1 AND study_plans.status = 'approved'
                ORDER BY students.student_number""",
                classId);
    }

    public int countSessions(SqlSession session, UUID classId) {
        return session.findExactlyOne(
                row -> row.integer("total"),
                "SELECT count(*)::integer AS total FROM class_sessions WHERE class_id = $1",
                classId);
    }

    public List<Score> findScores(SqlSession session, UUID classId) {
        return session.findAll(
                row -> new Score(row.uuid("assessment_id"), row.uuid("enrollment_id"), row.decimal("score")),
                """
                SELECT scores.assessment_id, scores.enrollment_id, scores.score
                FROM scores
                JOIN assessments ON assessments.id = scores.assessment_id
                WHERE assessments.class_id = $1""",
                classId);
    }

    public void saveScores(
            SqlSession session, UUID assessmentId, List<Assessment.ScoreInput> scores, UUID updatedBy, Instant now) {
        session.execute(
                """
                INSERT INTO scores (assessment_id, enrollment_id, score, updated_by, updated_at)
                SELECT $1, input.enrollment_id, input.score, $4, $5::bigint
                FROM unnest($2::uuid[], $3::text[]::numeric[]) AS input (enrollment_id, score)
                ON CONFLICT (assessment_id, enrollment_id) DO UPDATE SET
                    score = excluded.score, updated_by = excluded.updated_by, updated_at = excluded.updated_at""",
                assessmentId,
                scores.stream().map(Assessment.ScoreInput::enrollmentId).toArray(UUID[]::new),
                scores.stream().map(score -> score.score().toPlainString()).toArray(String[]::new),
                updatedBy, now);
    }

    public void updateGrade(SqlSession session, UUID enrollmentId, BigDecimal score, GradeScale grade, Instant now) {
        session.execute(
                """
                UPDATE enrollments SET final_score = $1, letter = $2, grade_point = $3, graded_at = $4
                WHERE id = $5""",
                score, grade.letter(), grade.gradePoint(), now, enrollmentId);
    }

    public void markGraded(SqlSession session, UUID classId, UUID gradedBy, Instant now) {
        session.execute(
                "UPDATE classes SET graded_at = $1, updated_by = $2, updated_at = $1 WHERE id = $3",
                now, gradedBy, classId);
    }

    public Optional<StudyPlan.Enrollment> lockEnrollment(SqlSession session, UUID id) {
        session.findAll(row -> true, "SELECT id FROM enrollments WHERE id = $1 FOR UPDATE", id);
        return new StudyPlanRepository().findEnrollment(session, id);
    }

    public void insertCorrection(
            SqlSession session,
            StudyPlan.Enrollment enrollment,
            BigDecimal newScore,
            String newLetter,
            String reason,
            UUID createdBy,
            Instant now) {
        session.execute(
                """
                INSERT INTO grade_corrections (
                    enrollment_id, old_score, old_letter, new_score, new_letter, reason, created_by, created_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8)""",
                enrollment.id(), enrollment.finalScore(), enrollment.letter(), newScore, newLetter, reason, createdBy,
                now);
    }

    /** Every published grade of the students, in the order of the semesters. */
    public List<Transcript.CourseResult> findResults(SqlSession session, List<UUID> studentIds) {
        return session.findAll(
                row -> new Transcript.CourseResult(
                        row.uuid("student_id"),
                        row.uuid("period_id"),
                        row.text("period_code"),
                        row.uuid("course_id"),
                        row.text("course_code"),
                        row.text("course_name"),
                        row.integer("credits"),
                        row.decimal("final_score"),
                        row.text("letter"),
                        row.decimal("grade_point")),
                """
                SELECT study_plans.student_id, study_plans.period_id, academic_periods.code AS period_code
                    , enrollments.course_id, courses.code AS course_code, courses.name AS course_name, courses.credits
                    , enrollments.final_score, enrollments.letter, enrollments.grade_point
                FROM study_plans
                JOIN academic_periods ON academic_periods.id = study_plans.period_id
                JOIN enrollments ON enrollments.study_plan_id = study_plans.id
                JOIN courses ON courses.id = enrollments.course_id
                WHERE study_plans.student_id = ANY($1) AND enrollments.graded_at IS NOT NULL
                ORDER BY academic_periods.starts_on, courses.code""",
                (Object) studentIds.toArray(UUID[]::new));
    }

    public Optional<UUID> findStudentOf(SqlSession session, UUID enrollmentId) {
        return session.findOne(
                row -> row.uuid("student_id"),
                """
                SELECT study_plans.student_id
                FROM enrollments
                JOIN study_plans ON study_plans.id = enrollments.study_plan_id
                WHERE enrollments.id = $1""",
                enrollmentId);
    }

    private static Assessment mapAssessment(ResultRow row) {
        return new Assessment(
                row.uuid("id"),
                row.uuid("class_id"),
                row.text("name"),
                row.choice("kind", Assessment.Kind.class),
                row.integer("weight"));
    }
}
