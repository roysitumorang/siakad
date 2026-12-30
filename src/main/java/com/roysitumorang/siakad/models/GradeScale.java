package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/** One step of the grading scale: from {@code minimumScore} up, the grade is {@code letter}. */
public record GradeScale(String letter, BigDecimal gradePoint, BigDecimal minimumScore) {
    /** GRD-02: the best grade the score reaches. MST-02 makes sure there is one for every score. */
    public static GradeScale of(BigDecimal score, List<GradeScale> scales) {
        return scales.stream()
                .filter(scale -> score.compareTo(scale.minimumScore()) >= 0)
                .max(Comparator.comparing(GradeScale::minimumScore))
                .orElseThrow(() -> new IllegalStateException("the grading scale has no grade for " + score));
    }
}
