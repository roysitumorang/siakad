package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The results of a student and what follows from them. All arithmetic of averages is here, without a database.
 *
 * @param courses the attempt that counts for each course
 */
public record Transcript(List<CourseResult> courses, int totalCredits, BigDecimal cumulativeGpa) {
    /** One published grade. */
    public record CourseResult(
            UUID studentId,
            UUID periodId,
            String periodCode,
            UUID courseId,
            String courseCode,
            String courseName,
            int credits,
            BigDecimal finalScore,
            String letter,
            BigDecimal gradePoint) {
    }

    /**
     * RES-02, RES-03: of each course the best attempt counts, in the average and for the credits passed.
     *
     * @param results every attempt, in any order
     */
    public static Transcript of(List<CourseResult> results, BigDecimal passingGradePoint) {
        Map<UUID, CourseResult> best = new LinkedHashMap<>();
        for (CourseResult result : results) {
            best.merge(result.courseId(), result, (one, other) ->
                    other.gradePoint().compareTo(one.gradePoint()) > 0 ? other : one);
        }
        List<CourseResult> courses = List.copyOf(best.values());
        int totalCredits = courses.stream()
                .filter(course -> course.gradePoint().compareTo(passingGradePoint) >= 0)
                .mapToInt(CourseResult::credits)
                .sum();
        return new Transcript(courses, totalCredits, average(courses));
    }

    /** RES-01: Σ(credits × point) ÷ Σ credits, with two decimals; null without a course. */
    public static BigDecimal average(List<CourseResult> results) {
        int credits = results.stream().mapToInt(CourseResult::credits).sum();
        if (credits == 0) {
            return null;
        }
        return results.stream()
                .map(result -> result.gradePoint().multiply(BigDecimal.valueOf(result.credits())))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(credits), 2, RoundingMode.HALF_UP);
    }

    /** The courses passed, for prerequisites and graduation. */
    public Set<UUID> passedCourseIds(BigDecimal passingGradePoint) {
        return courses.stream()
                .filter(course -> course.gradePoint().compareTo(passingGradePoint) >= 0)
                .map(CourseResult::courseId)
                .collect(Collectors.toSet());
    }
}
