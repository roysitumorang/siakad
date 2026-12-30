package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.Event;
import com.roysitumorang.siakad.models.StudentSemester;
import com.roysitumorang.siakad.models.Transcript;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.GradeRepository;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import com.roysitumorang.siakad.repositories.StudentRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Averages, results of a semester (KHS) and transcripts. Rules: docs/specs/12-results.md. */
public final class ResultService {
    private final Database database;
    private final GradeRepository gradeRepository;
    private final StudentRepository studentRepository;
    private final SettingRepository settingRepository;
    private final CampusClock clock;

    /** The results of one semester: the student's status with the averages, and the courses. */
    public record SemesterResult(StudentSemester semester, List<Transcript.CourseResult> courses) {
    }

    public ResultService(
            Database database,
            GradeRepository gradeRepository,
            StudentRepository studentRepository,
            SettingRepository settingRepository,
            CampusClock clock) {
        this.database = database;
        this.gradeRepository = gradeRepository;
        this.studentRepository = studentRepository;
        this.settingRepository = settingRepository;
        this.clock = clock;
    }

    public Transcript findTranscript(UUID studentId) {
        return findTranscript(database, studentId);
    }

    /** Calculated from the grades themselves, so it is right also a moment before the event arrives. */
    public Transcript findTranscript(SqlSession session, UUID studentId) {
        return Transcript.of(
                gradeRepository.findResults(session, List.of(studentId)),
                settingRepository.find(session).passingGradePoint());
    }

    public Set<UUID> findPassedCourseIds(SqlSession session, UUID studentId) {
        BigDecimal passingGradePoint = settingRepository.find(session).passingGradePoint();
        return Transcript.of(gradeRepository.findResults(session, List.of(studentId)), passingGradePoint)
                .passedCourseIds(passingGradePoint);
    }

    public SemesterResult findSemesterResult(UUID studentId, UUID periodId) {
        StudentSemester semester = studentRepository.findSemester(database, studentId, periodId)
                .orElseThrow(() -> ApplicationException.notFound("semester of the student"));
        List<Transcript.CourseResult> courses = gradeRepository.findResults(database, List.of(studentId)).stream()
                .filter(result -> result.periodId().equals(periodId))
                .toList();
        return new SemesterResult(semester, courses);
    }

    /** The event class.graded. */
    public void updateClass(SqlSession transaction, Event event) {
        List<UUID> studentIds = gradeRepository.findMembers(transaction, event.recordId()).stream()
                .map(GradeRepository.Member::studentId)
                .toList();
        recalculate(transaction, studentIds);
    }

    /** The event grade.corrected. */
    public void updateStudent(SqlSession transaction, Event event) {
        gradeRepository.findStudentOf(transaction, event.recordId())
                .ifPresent(studentId -> recalculate(transaction, List.of(studentId)));
    }

    /**
     * RES-04: calculates every semester of the students again from the grades. Running it twice, or for two classes at
     * once, ends with the same numbers: the lock comes before the grades are read.
     */
    private void recalculate(SqlSession transaction, List<UUID> studentIds) {
        List<StudentSemester> semesters = studentRepository.lockSemesters(transaction, studentIds);
        BigDecimal passingGradePoint = settingRepository.find(transaction).passingGradePoint();
        Map<UUID, List<Transcript.CourseResult>> results = gradeRepository.findResults(transaction, studentIds).stream()
                .collect(Collectors.groupingBy(Transcript.CourseResult::studentId));
        // the semesters come by student and then by date, so everything seen of a student is from before or now
        Map<UUID, List<Transcript.CourseResult>> untilNow = new HashMap<>();
        for (StudentSemester semester : semesters) {
            List<Transcript.CourseResult> now = results.getOrDefault(semester.studentId(), List.of()).stream()
                    .filter(result -> result.periodId().equals(semester.periodId()))
                    .toList();
            List<Transcript.CourseResult> all =
                    untilNow.computeIfAbsent(semester.studentId(), id -> new ArrayList<>());
            all.addAll(now);
            Transcript transcript = Transcript.of(all, passingGradePoint);
            int credits = now.stream().mapToInt(Transcript.CourseResult::credits).sum();
            studentRepository.updateResults(
                    transaction, semester.id(), credits, Transcript.average(now), transcript.totalCredits(),
                    transcript.cumulativeGpa(), clock.now());
        }
    }
}
