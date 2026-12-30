package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything a lecturer sees of a class's grades. Until the grades are published, the final ones are a preview. */
public record Gradebook(UUID classId, Instant gradedAt, int sessionCount, List<Assessment> assessments, List<Row> rows) {
    /** @param scores by the id of the assessment; what is missing counts as 0 */
    public record Row(
            UUID enrollmentId,
            UUID studentId,
            String studentNumber,
            String studentName,
            int attendancePercent,
            Map<UUID, BigDecimal> scores,
            BigDecimal finalScore,
            String letter,
            BigDecimal gradePoint) {
    }
}
