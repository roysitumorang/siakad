package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.util.UUID;

/** The lines of the reports. */
public final class Report {
    private Report() {
    }

    /** RPT-01 */
    public record StudentCount(
            UUID studyProgramId, String studyProgramName, long active, long graduated, long droppedOut, long resigned) {
    }

    /** RPT-02 */
    public record Tuition(
            UUID studyProgramId,
            String studyProgramName,
            long invoiceCount,
            long billed,
            long discounts,
            long paid,
            long outstanding) {
    }

    /** RPT-03: {@code credits} are the lecturer's share of the credits of their classes. */
    public record TeachingLoad(
            UUID lecturerId, String lecturerName, long classCount, BigDecimal credits, long sessionCount) {
    }

    /** RPT-04 */
    public record GradeCount(String letter, long total) {
    }
}
