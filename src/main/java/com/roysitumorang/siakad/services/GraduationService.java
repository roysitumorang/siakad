package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.Curriculum;
import com.roysitumorang.siakad.models.Graduation;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Student;
import com.roysitumorang.siakad.models.StudentSemester;
import com.roysitumorang.siakad.models.StudyProgram;
import com.roysitumorang.siakad.models.Transcript;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.GraduationRepository;
import com.roysitumorang.siakad.repositories.InvoiceRepository;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import com.roysitumorang.siakad.repositories.StudentRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Graduations (yudisium). Rules: docs/specs/13-graduations.md. */
public final class GraduationService {
    private final Database database;
    private final GraduationRepository graduationRepository;
    private final StudentRepository studentRepository;
    private final InvoiceRepository invoiceRepository;
    private final SettingRepository settingRepository;
    private final AcademicService academicService;
    private final CourseService courseService;
    private final StudentService studentService;
    private final ResultService resultService;
    private final CampusClock clock;

    public GraduationService(
            Database database,
            GraduationRepository graduationRepository,
            StudentRepository studentRepository,
            InvoiceRepository invoiceRepository,
            SettingRepository settingRepository,
            AcademicService academicService,
            CourseService courseService,
            StudentService studentService,
            ResultService resultService,
            CampusClock clock) {
        this.database = database;
        this.graduationRepository = graduationRepository;
        this.studentRepository = studentRepository;
        this.invoiceRepository = invoiceRepository;
        this.settingRepository = settingRepository;
        this.academicService = academicService;
        this.courseService = courseService;
        this.studentService = studentService;
        this.resultService = resultService;
        this.clock = clock;
    }

    public Page<Graduation> findGraduations(Graduation.Filter filter, PageRequest page) {
        return graduationRepository.findGraduations(database, filter, page);
    }

    private Graduation findGraduation(UUID id) {
        return graduationRepository.findGraduation(database, id)
                .orElseThrow(() -> ApplicationException.notFound("graduation"));
    }

    public Graduation.Eligibility findEligibility(UUID studentId) {
        Student student = studentService.findStudent(studentId);
        return check(
                database, student, academicService.findProgram(student.studyProgramId()),
                courseService.findCurriculum(student.curriculumId()));
    }

    /** GRA-01, GRA-02: everything that is missing at once, so that nobody has to come back for the next reason. */
    private Graduation.Eligibility check(
            SqlSession session, Student student, StudyProgram program, Curriculum curriculum) {
        BigDecimal passingGradePoint = settingRepository.find(session).passingGradePoint();
        Transcript transcript = resultService.findTranscript(session, student.id());
        Set<UUID> passed = transcript.passedCourseIds(passingGradePoint);
        List<String> missing = new ArrayList<>();
        if (student.status() != Student.Status.ACTIVE) {
            missing.add("the student is " + student.status().value().replace('_', ' '));
        }
        if (transcript.totalCredits() < program.requiredCredits()) {
            missing.add(transcript.totalCredits() + " of " + program.requiredCredits() + " credits are passed");
        }
        List<String> courses = curriculum.courses().stream()
                .filter(course -> course.isRequired() && !passed.contains(course.courseId()))
                .map(Curriculum.Item::code)
                .toList();
        if (!courses.isEmpty()) {
            missing.add("required courses aren't passed: " + String.join(", ", courses));
        }
        if (transcript.cumulativeGpa() == null || transcript.cumulativeGpa().compareTo(program.minimumGpa()) < 0) {
            missing.add("the cumulative average is below " + program.minimumGpa());
        }
        if (graduationRepository.hasUngradedClass(session, student.id())) {
            missing.add("a class isn't graded yet");
        }
        if (invoiceRepository.hasUnpaid(session, student.id())) {
            missing.add("an invoice isn't paid");
        }
        if (!program.isAccreditedOn(clock.today())) {
            missing.add("the study program isn't accredited");
        }
        return new Graduation.Eligibility(transcript.totalCredits(), transcript.cumulativeGpa(), missing);
    }

    public Graduation request(UUID studentId, String thesisTitle, UUID createdBy) {
        requireReady(findEligibility(studentId));
        return findGraduation(graduationRepository.insert(database, studentId, thesisTitle, createdBy, clock.now()));
    }

    /** GRA-03: checks again, because a grade may have been corrected since the request. */
    public Graduation approve(UUID id, Graduation.Approval approval, UUID approvedBy) {
        Graduation graduation = findGraduation(id);
        if (approval.graduatedOn().isAfter(clock.today())) {
            throw ApplicationException.ruleBroken("graduated_on can't be in the future");
        }
        Student found = studentService.findStudent(graduation.studentId());
        StudyProgram program = academicService.findProgram(found.studyProgramId());
        Curriculum curriculum = courseService.findCurriculum(found.curriculumId());
        database.inTransaction(transaction -> {
            lockRequested(transaction, id);
            Student student = studentRepository.lockStudent(transaction, found.id()).orElseThrow();
            Graduation.Eligibility eligibility = check(transaction, student, program, curriculum);
            requireReady(eligibility);
            int semesters = studentRepository.findSemesters(transaction, student.id()).stream()
                    .mapToInt(StudentSemester::semesterNumber)
                    .max()
                    .orElse(0);
            Graduation.Predicate predicate = Graduation.Predicate.of(
                    program.degree(), eligibility.cumulativeGpa(), semesters <= program.normalSemesters());
            graduationRepository.approve(
                    transaction, id, approval, eligibility, predicate, approvedBy, clock.now());
            studentRepository.leave(
                    transaction,
                    student.id(),
                    new Student.Leaving(Student.Status.GRADUATED, approval.graduatedOn(), null),
                    approvedBy,
                    clock.now());
            return null;
        });
        return findGraduation(id);
    }

    public Graduation reject(UUID id, String note, UUID rejectedBy) {
        database.inTransaction(transaction -> {
            lockRequested(transaction, id);
            graduationRepository.reject(transaction, id, note, rejectedBy, clock.now());
            return null;
        });
        return findGraduation(id);
    }

    private void lockRequested(SqlSession transaction, UUID id) {
        Graduation graduation = graduationRepository.lockGraduation(transaction, id)
                .orElseThrow(() -> ApplicationException.notFound("graduation"));
        if (graduation.status() != Graduation.Status.REQUESTED) {
            throw ApplicationException.ruleBroken("the graduation is already " + graduation.status().value());
        }
    }

    private static void requireReady(Graduation.Eligibility eligibility) {
        if (!eligibility.missing().isEmpty()) {
            throw ApplicationException.ruleBroken(
                    "the student can't graduate yet: " + String.join("; ", eligibility.missing()));
        }
    }
}
