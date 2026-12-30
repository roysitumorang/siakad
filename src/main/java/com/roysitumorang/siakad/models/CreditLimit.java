package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/** With an average of at least {@code minimumGpa} last semester a student may take {@code maximumCredits}. */
public record CreditLimit(BigDecimal minimumGpa, int maximumCredits) {
    /**
     * KRS-02: how many credits a student may take.
     *
     * @param lastGpa the average of the last semester with grades (IPS), null when there is none yet
     */
    public static int of(
            AcademicPeriod.Term term, int semesterNumber, BigDecimal lastGpa, List<CreditLimit> limits, Setting setting) {
        if (term == AcademicPeriod.Term.SHORT) {
            return setting.shortTermCredits();
        }
        if (lastGpa == null) {
            return setting.firstYearCredits();
        }
        int byGpa = limits.stream()
                .filter(limit -> lastGpa.compareTo(limit.minimumGpa()) >= 0)
                .max(Comparator.comparing(CreditLimit::minimumGpa))
                .orElseThrow(() -> new IllegalStateException("there is no credit limit for " + lastGpa))
                .maximumCredits();
        return semesterNumber <= 2 ? Math.min(byGpa, setting.firstYearCredits()) : byGpa;
    }
}
