package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What a student takes in a semester (KRS). {@code enrollments} is null in a list. */
public record StudyPlan(
        UUID id,
        UUID studentId,
        String studentNumber,
        String studentName,
        UUID advisorId,
        UUID periodId,
        String periodCode,
        Status status,
        int maximumCredits,
        int credits,
        String note,
        UUID decidedBy,
        Instant decidedAt,
        List<Enrollment> enrollments,
        Instant createdAt,
        Instant updatedAt) {

    /** KRS-07: draft → submitted → approved; the advisor can send it back to draft. */
    public enum Status implements TextValue { DRAFT, SUBMITTED, APPROVED }

    public record Filter(UUID periodId, Status status, UUID advisorId, UUID studentId) {
    }

    /** A line of the plan: a class, and its grade once it is published. */
    public record Enrollment(
            UUID id,
            UUID studyPlanId,
            UUID classId,
            UUID courseId,
            String courseCode,
            String courseName,
            String className,
            int credits,
            BigDecimal finalScore,
            String letter,
            BigDecimal gradePoint) {
    }

    public StudyPlan withEnrollments(List<Enrollment> items) {
        return new StudyPlan(
                id, studentId, studentNumber, studentName, advisorId, periodId, periodCode, status, maximumCredits,
                credits, note, decidedBy, decidedAt, items, createdAt, updatedAt);
    }
}
