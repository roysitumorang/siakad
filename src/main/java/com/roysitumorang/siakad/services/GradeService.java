package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.Assessment;
import com.roysitumorang.siakad.models.CourseClass;
import com.roysitumorang.siakad.models.CurrentUser;
import com.roysitumorang.siakad.models.EventName;
import com.roysitumorang.siakad.models.GradeScale;
import com.roysitumorang.siakad.models.Gradebook;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.StudyPlan;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.GradeRepository;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Assessments, scores and grades. Rules: docs/specs/11-grades.md; the arithmetic is in {@link GradeCalculator}. */
public final class GradeService {
    private final Database database;
    private final GradeRepository gradeRepository;
    private final SettingRepository settingRepository;
    private final ClassService classService;
    private final AcademicService academicService;
    private final EventService eventService;
    private final CampusClock clock;

    public GradeService(
            Database database,
            GradeRepository gradeRepository,
            SettingRepository settingRepository,
            ClassService classService,
            AcademicService academicService,
            EventService eventService,
            CampusClock clock) {
        this.database = database;
        this.gradeRepository = gradeRepository;
        this.settingRepository = settingRepository;
        this.classService = classService;
        this.academicService = academicService;
        this.eventService = eventService;
        this.clock = clock;
    }

    /** GRD-01: the weights are fixed once the first score is in. */
    public List<Assessment> replaceAssessments(
            UUID classId, List<Assessment.Input> assessments, CurrentUser currentUser) {
        classService.findClassFor(classId, currentUser);
        return database.inTransaction(transaction -> {
            classService.lockUngraded(transaction, classId);
            if (!gradeRepository.findScores(transaction, classId).isEmpty()) {
                throw ApplicationException.ruleBroken("the assessments can't change once there are scores");
            }
            gradeRepository.replaceAssessments(transaction, classId, assessments);
            return gradeRepository.findAssessments(transaction, classId);
        });
    }

    public Gradebook findGradebook(UUID classId, CurrentUser currentUser) {
        classService.findClassFor(classId, currentUser);
        return readGradebook(database, classService.findClass(classId));
    }

    private Gradebook readGradebook(SqlSession session, CourseClass courseClass) {
        List<Assessment> assessments = gradeRepository.findAssessments(session, courseClass.id());
        int sessionCount = gradeRepository.countSessions(session, courseClass.id());
        int minimumPercent = settingRepository.find(session).minimumAttendancePercent();
        List<GradeScale> scales = settingRepository.findGradeScales(session);
        Map<UUID, Map<UUID, BigDecimal>> scores = new HashMap<>();
        for (GradeRepository.Score score : gradeRepository.findScores(session, courseClass.id())) {
            scores.computeIfAbsent(score.enrollmentId(), id -> new HashMap<>()).put(score.assessmentId(), score.score());
        }
        List<Gradebook.Row> rows = new ArrayList<>();
        for (GradeRepository.Member member : gradeRepository.findMembers(session, courseClass.id())) {
            Map<UUID, BigDecimal> own = scores.getOrDefault(member.enrollmentId(), Map.of());
            int percent = GradeCalculator.attendancePercent(member.attendedSessions(), sessionCount);
            BigDecimal finalScore = member.finalScore();
            GradeScale grade = new GradeScale(member.letter(), member.gradePoint(), null);
            if (finalScore == null) {
                finalScore = GradeCalculator.finalScore(assessments, own, percent >= minimumPercent);
                grade = GradeScale.of(finalScore, scales);
            }
            rows.add(new Gradebook.Row(
                    member.enrollmentId(), member.studentId(), member.studentNumber(), member.studentName(), percent,
                    own, finalScore, grade.letter(), grade.gradePoint()));
        }
        return new Gradebook(courseClass.id(), courseClass.gradedAt(), sessionCount, assessments, rows);
    }

    public Gradebook saveScores(UUID assessmentId, List<Assessment.ScoreInput> scores, CurrentUser currentUser) {
        Assessment assessment = gradeRepository.findAssessment(database, assessmentId)
                .orElseThrow(() -> ApplicationException.notFound("assessment"));
        classService.findClassFor(assessment.classId(), currentUser);
        return database.inTransaction(transaction -> {
            CourseClass courseClass = classService.lockUngraded(transaction, assessment.classId());
            // the assessments may have been replaced before the lock
            gradeRepository.findAssessment(transaction, assessmentId)
                    .orElseThrow(() -> ApplicationException.notFound("assessment"));
            Set<UUID> members = gradeRepository.findMembers(transaction, courseClass.id()).stream()
                    .map(GradeRepository.Member::enrollmentId)
                    .collect(Collectors.toSet());
            if (!scores.stream().allMatch(score -> members.contains(score.enrollmentId()))) {
                throw ApplicationException.ruleBroken(
                        "one of the students isn't in the class, or their plan isn't approved");
            }
            gradeRepository.saveScores(transaction, assessmentId, scores, currentUser.id(), clock.now());
            return readGradebook(transaction, courseClass);
        });
    }

    /** GRD-04: fixes the grades of the class and shows them to the students. */
    public Gradebook publish(UUID classId, CurrentUser currentUser) {
        CourseClass found = classService.findClassFor(classId, currentUser);
        AcademicPeriod period = academicService.findPeriod(found.periodId());
        if (currentUser.role() == Role.LECTURER && clock.today().isAfter(period.gradingEndsOn())) {
            throw ApplicationException.ruleBroken(
                    "grades were due on " + period.gradingEndsOn() + "; ask the academic office");
        }
        database.inTransaction(transaction -> {
            CourseClass courseClass = classService.lockUngraded(transaction, classId);
            Gradebook gradebook = readGradebook(transaction, courseClass);
            requireComplete(gradebook);
            Instant now = clock.now();
            for (Gradebook.Row row : gradebook.rows()) {
                GradeScale grade = new GradeScale(row.letter(), row.gradePoint(), null);
                gradeRepository.updateGrade(transaction, row.enrollmentId(), row.finalScore(), grade, now);
            }
            gradeRepository.markGraded(transaction, classId, currentUser.id(), now);
            eventService.publish(transaction, EventName.CLASS_GRADED, classId);
            return null;
        });
        return findGradebook(classId, currentUser);
    }

    /** An assessment without a single score was forgotten, more likely than failed by everyone. */
    private static void requireComplete(Gradebook gradebook) {
        if (gradebook.rows().isEmpty()) {
            throw ApplicationException.ruleBroken("the class has no students with an approved study plan");
        }
        if (gradebook.assessments().isEmpty()) {
            throw ApplicationException.ruleBroken("the class has no assessments");
        }
        for (Assessment assessment : gradebook.assessments()) {
            if (gradebook.rows().stream().noneMatch(row -> row.scores().containsKey(assessment.id()))) {
                throw ApplicationException.ruleBroken(assessment.name() + " has no scores yet");
            }
        }
    }

    /** GRD-05 */
    public StudyPlan.Enrollment correct(UUID enrollmentId, BigDecimal score, String reason, UUID correctedBy) {
        return database.inTransaction(transaction -> {
            StudyPlan.Enrollment enrollment = gradeRepository.lockEnrollment(transaction, enrollmentId)
                    .orElseThrow(() -> ApplicationException.notFound("grade"));
            if (enrollment.finalScore() == null) {
                throw ApplicationException.ruleBroken("the grade isn't published yet; the lecturer can still change it");
            }
            GradeScale grade = GradeScale.of(score, settingRepository.findGradeScales(transaction));
            gradeRepository.insertCorrection(
                    transaction, enrollment, score, grade.letter(), reason, correctedBy, clock.now());
            gradeRepository.updateGrade(transaction, enrollmentId, score, grade, clock.now());
            eventService.publish(transaction, EventName.GRADE_CORRECTED, enrollmentId);
            return gradeRepository.lockEnrollment(transaction, enrollmentId).orElseThrow();
        });
    }
}
