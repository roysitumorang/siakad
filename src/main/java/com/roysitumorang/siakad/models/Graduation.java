package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A student's request to graduate (yudisium), and the decision. */
public record Graduation(
        UUID id,
        UUID studentId,
        String studentNumber,
        String studentName,
        String studyProgramName,
        String thesisTitle,
        Status status,
        String note,
        Integer totalCredits,
        BigDecimal cumulativeGpa,
        Predicate predicate,
        String diplomaNumber,
        LocalDate graduatedOn,
        UUID decidedBy,
        Instant decidedAt,
        Instant createdAt,
        Instant updatedAt) {

    public enum Status implements TextValue { REQUESTED, APPROVED, REJECTED }

    /** Memuaskan, sangat memuaskan, and dengan pujian. */
    public enum Predicate implements TextValue {
        NONE, SATISFACTORY, VERY_SATISFACTORY, CUM_LAUDE;

        /**
         * GRA-04.
         *
         * @param isInTime whether the student needed no more semesters than the program plans; without it nobody
         *                 graduates cum laude
         */
        public static Predicate of(StudyProgram.Degree degree, BigDecimal cumulativeGpa, boolean isInTime) {
            boolean isUndergraduate = degree.isUndergraduate();
            if (cumulativeGpa.compareTo(new BigDecimal(isUndergraduate ? "3.50" : "3.75")) > 0) {
                return isInTime ? CUM_LAUDE : VERY_SATISFACTORY;
            }
            if (cumulativeGpa.compareTo(new BigDecimal(isUndergraduate ? "3.00" : "3.50")) > 0) {
                return VERY_SATISFACTORY;
            }
            return cumulativeGpa.compareTo(new BigDecimal(isUndergraduate ? "2.76" : "3.00")) >= 0 ? SATISFACTORY : NONE;
        }
    }

    /** What the student still misses; ready when {@code missing} is empty. */
    public record Eligibility(int totalCredits, BigDecimal cumulativeGpa, List<String> missing) {
    }

    public record Approval(String diplomaNumber, LocalDate graduatedOn) {
    }

    public record Filter(Status status, UUID studentId) {
    }
}
