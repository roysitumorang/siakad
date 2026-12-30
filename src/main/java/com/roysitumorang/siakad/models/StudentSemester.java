package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A student in one semester (AKM in PDDikti).
 *
 * @param gpa           the average of the semester (IPS), null until a course is graded
 * @param totalCredits  the credits passed until the end of this semester
 * @param cumulativeGpa the average until the end of this semester (IPK)
 */
public record StudentSemester(
        UUID id,
        UUID studentId,
        UUID periodId,
        String periodCode,
        AcademicPeriod.Term term,
        int semesterNumber,
        Status status,
        String reason,
        int credits,
        BigDecimal gpa,
        int totalCredits,
        BigDecimal cumulativeGpa) {

    /** Aktif, cuti, and non-aktif for someone who didn't register. */
    public enum Status implements TextValue { ACTIVE, ON_LEAVE, INACTIVE }
}
