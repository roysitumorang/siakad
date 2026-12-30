package com.roysitumorang.siakad.models;

import com.roysitumorang.siakad.services.GradeCalculator;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules of studying that need no database. */
class AcademicRulesTest {
    private static final BigDecimal PASS = decimal("2.00");
    private static final Setting SETTING = new Setting("", null, null, 20, 9, 75, PASS, 2, 30, 12);
    private static final List<CreditLimit> LIMITS = List.of(
            new CreditLimit(decimal("3.00"), 24), new CreditLimit(decimal("2.00"), 18), new CreditLimit(decimal("0"), 12));

    private static BigDecimal decimal(String text) {
        return new BigDecimal(text);
    }

    private static int limit(AcademicPeriod.Term term, int semester, String gpa) {
        return CreditLimit.of(term, semester, gpa == null ? null : decimal(gpa), LIMITS, SETTING);
    }

    @Test
    @DisplayName("STU-01: a student number is the year, the program and a serial number")
    void studentNumbers() {
        assertEquals("27552010007", Student.numberOf(2027, "55201", 7));
        assertEquals("0555120123", Student.numberOf(2105, "5512", 123));
    }

    @Test
    @DisplayName("KRS-02: the average of the last semester decides how much a student may take")
    void creditLimits() {
        assertEquals(20, limit(AcademicPeriod.Term.ODD, 1, null));
        assertEquals(20, limit(AcademicPeriod.Term.EVEN, 2, "3.90"));
        assertEquals(12, limit(AcademicPeriod.Term.EVEN, 2, "1.99"));
        assertEquals(24, limit(AcademicPeriod.Term.ODD, 3, "3.00"));
        assertEquals(18, limit(AcademicPeriod.Term.ODD, 3, "2.99"));
        assertEquals(9, limit(AcademicPeriod.Term.SHORT, 4, "4.00"));
    }

    private static Transcript.CourseResult result(UUID course, int credits, String point) {
        return new Transcript.CourseResult(null, null, null, course, null, null, credits, null, null, decimal(point));
    }

    @Test
    @DisplayName("RES-01: the average weighs each course by its credits")
    void average() {
        assertEquals(decimal("3.43"), Transcript.average(List.of(
                result(UUID.randomUUID(), 4, "4.00"), result(UUID.randomUUID(), 3, "2.67"))));
        assertNull(Transcript.average(List.of()));
    }

    @Test
    @DisplayName("RES-02, RES-03: the best attempt counts, and only a pass brings credits")
    void bestAttempts() {
        UUID repeated = UUID.randomUUID();
        UUID failed = UUID.randomUUID();
        Transcript transcript = Transcript.of(List.of(
                result(repeated, 3, "1.00"), result(failed, 2, "1.00"), result(repeated, 3, "3.00"),
                result(repeated, 3, "2.00")), PASS);
        assertEquals(2, transcript.courses().size());
        assertEquals(3, transcript.totalCredits());
        assertEquals(decimal("2.20"), transcript.cumulativeGpa());
        assertTrue(transcript.passedCourseIds(PASS).contains(repeated));
        assertFalse(transcript.passedCourseIds(PASS).contains(failed));
    }

    @Test
    @DisplayName("GRD-02, GRD-03, SES-04: the final score, without the exam for who was absent too often")
    void finalScores() {
        Assessment work = new Assessment(UUID.randomUUID(), null, "Tugas", Assessment.Kind.COURSEWORK, 30);
        Assessment midterm = new Assessment(UUID.randomUUID(), null, "UTS", Assessment.Kind.MIDTERM_EXAM, 30);
        Assessment exam = new Assessment(UUID.randomUUID(), null, "UAS", Assessment.Kind.FINAL_EXAM, 40);
        List<Assessment> assessments = List.of(work, midterm, exam);
        Map<UUID, BigDecimal> scores = Map.of(work.id(), decimal("87.35"), exam.id(), decimal("70"));
        assertEquals(decimal("54.21"), GradeCalculator.finalScore(assessments, scores, true));
        assertEquals(decimal("26.21"), GradeCalculator.finalScore(assessments, scores, false));
        assertEquals(100, GradeCalculator.attendancePercent(0, 0));
        assertEquals(68, GradeCalculator.attendancePercent(11, 16));
        assertEquals(75, GradeCalculator.attendancePercent(12, 16));
    }

    @Test
    @DisplayName("GRD-02: a score gets the best grade it reaches")
    void gradeScales() {
        List<GradeScale> scales = List.of(
                new GradeScale("A", decimal("4"), decimal("85")), new GradeScale("E", decimal("0"), decimal("0")));
        assertEquals("A", GradeScale.of(decimal("85.00"), scales).letter());
        assertEquals("E", GradeScale.of(decimal("84.99"), scales).letter());
        assertEquals("E", GradeScale.of(decimal("0"), scales).letter());
    }

    @Test
    @DisplayName("GRA-02: accredited until the last day")
    void accreditation() {
        LocalDate day = LocalDate.of(2027, 6, 2);
        assertTrue(program(StudyProgram.Accreditation.PROVISIONAL, day).isAccreditedOn(day));
        assertFalse(program(StudyProgram.Accreditation.EXCELLENT, day.minusDays(1)).isAccreditedOn(day));
        assertFalse(program(StudyProgram.Accreditation.NONE, null).isAccreditedOn(day));
    }

    private static StudyProgram program(StudyProgram.Accreditation accreditation, LocalDate expiresOn) {
        return new StudyProgram(null, null, null, null, null, null, null, null, 0, null, 0, accreditation, expiresOn,
                null, null);
    }

    private static Graduation.Predicate predicate(StudyProgram.Degree degree, String gpa, boolean isInTime) {
        return Graduation.Predicate.of(degree, decimal(gpa), isInTime);
    }

    @Test
    @DisplayName("GRA-04: the predicate, stricter for a master")
    void predicates() {
        assertEquals(Graduation.Predicate.CUM_LAUDE, predicate(StudyProgram.Degree.S1, "3.51", true));
        assertEquals(Graduation.Predicate.VERY_SATISFACTORY, predicate(StudyProgram.Degree.S1, "3.51", false));
        assertEquals(Graduation.Predicate.VERY_SATISFACTORY, predicate(StudyProgram.Degree.S1, "3.50", true));
        assertEquals(Graduation.Predicate.SATISFACTORY, predicate(StudyProgram.Degree.S1, "2.76", true));
        assertEquals(Graduation.Predicate.NONE, predicate(StudyProgram.Degree.S1, "2.75", true));
        assertEquals(Graduation.Predicate.VERY_SATISFACTORY, predicate(StudyProgram.Degree.S2, "3.75", true));
        assertEquals(Graduation.Predicate.SATISFACTORY, predicate(StudyProgram.Degree.S2, "3.00", true));
    }

    @Test
    @DisplayName("EVT-04: the wait before each new attempt")
    void retryDelays() {
        assertEquals(List.of(10L, 40L, 90L, 160L), java.util.stream.IntStream.rangeClosed(1, 4)
                .mapToObj(attempt -> Event.retryDelay(attempt).toSeconds()).toList());
        assertEquals(Duration.ofSeconds(10), Event.retryDelay(1));
    }
}
