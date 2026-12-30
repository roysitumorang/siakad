package com.roysitumorang.siakad.models;

import java.math.BigDecimal;

/**
 * The university and its rules, one row edited by an admin.
 *
 * @param firstYearCredits         the most credits (SKS) in semesters 1 and 2
 * @param shortTermCredits         the most credits in a short term
 * @param minimumAttendancePercent below this a student's final exam doesn't count
 * @param passingGradePoint        a course is passed with at least this point, 2.00 is a C
 * @param maximumLeaveSemesters    how many semesters a student may be on leave
 * @param reminderDays             warn this many days before a contract or an accreditation ends
 * @param annualLeaveDays          annual leave per employee per calendar year
 */
public record Setting(
        String universityName,
        String address,
        String phone,
        int firstYearCredits,
        int shortTermCredits,
        int minimumAttendancePercent,
        BigDecimal passingGradePoint,
        int maximumLeaveSemesters,
        int reminderDays,
        int annualLeaveDays) {
}
