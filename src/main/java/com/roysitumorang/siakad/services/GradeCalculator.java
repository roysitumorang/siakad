package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.models.Assessment;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Calculates a final score. It only calculates: {@link GradeService} reads what it needs and stores the result, so the
 * rules GRD-02 and GRD-03 of docs/specs/11-grades.md can be read and tested here alone.
 */
public final class GradeCalculator {
    private GradeCalculator() {
    }

    /** SES-04: the sessions the student wasn't absent from. Before the first session nobody missed one. */
    public static int attendancePercent(int attendedSessions, int sessions) {
        return sessions == 0 ? 100 : attendedSessions * 100 / sessions;
    }

    /**
     * GRD-02: Σ(score × weight) ÷ 100, with two decimals; a missing score is 0.
     *
     * @param mayTakeFinalExam false when the student was absent too often: then the final exam counts as 0 (GRD-03)
     */
    public static BigDecimal finalScore(
            List<Assessment> assessments, Map<UUID, BigDecimal> scores, boolean mayTakeFinalExam) {
        BigDecimal total = BigDecimal.ZERO;
        for (Assessment assessment : assessments) {
            if (assessment.kind() == Assessment.Kind.FINAL_EXAM && !mayTakeFinalExam) {
                continue;
            }
            BigDecimal score = scores.getOrDefault(assessment.id(), BigDecimal.ZERO);
            total = total.add(score.multiply(BigDecimal.valueOf(assessment.weight())));
        }
        return total.divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }
}
