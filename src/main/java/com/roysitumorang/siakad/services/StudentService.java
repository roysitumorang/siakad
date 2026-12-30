package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.helper.PasswordHasher;
import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.CurrentUser;
import com.roysitumorang.siakad.models.Event;
import com.roysitumorang.siakad.models.Invoice;
import com.roysitumorang.siakad.models.Lecturer;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.Student;
import com.roysitumorang.siakad.models.StudentSemester;
import com.roysitumorang.siakad.models.StudyProgram;
import com.roysitumorang.siakad.models.User;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.InvoiceRepository;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import com.roysitumorang.siakad.repositories.StudentRepository;
import com.roysitumorang.siakad.repositories.StudyPlanRepository;
import com.roysitumorang.siakad.repositories.UserRepository;
import com.roysitumorang.siakad.router.Access;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Students and their semesters. Rules: docs/specs/04-students.md. */
public final class StudentService {
    private final Database database;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final InvoiceRepository invoiceRepository;
    private final StudyPlanRepository studyPlanRepository;
    private final SettingRepository settingRepository;
    private final AcademicService academicService;
    private final CourseService courseService;
    private final EmployeeService employeeService;
    private final CampusClock clock;

    public StudentService(
            Database database,
            StudentRepository studentRepository,
            UserRepository userRepository,
            InvoiceRepository invoiceRepository,
            StudyPlanRepository studyPlanRepository,
            SettingRepository settingRepository,
            AcademicService academicService,
            CourseService courseService,
            EmployeeService employeeService,
            CampusClock clock) {
        this.database = database;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.invoiceRepository = invoiceRepository;
        this.studyPlanRepository = studyPlanRepository;
        this.settingRepository = settingRepository;
        this.academicService = academicService;
        this.courseService = courseService;
        this.employeeService = employeeService;
        this.clock = clock;
    }

    /** STU-05: lecturers see their advisees, whatever they filter by. */
    public Page<Student> findStudents(Student.Filter filter, CurrentUser currentUser, PageRequest page) {
        Student.Filter allowed = currentUser.role() != Role.LECTURER ? filter : new Student.Filter(
                filter.keyword(), filter.studyProgramId(), filter.status(), currentUser.requireEmployeeId());
        return studentRepository.findStudents(database, allowed, page).map(student -> hideFrom(currentUser, student));
    }

    public Student findStudent(UUID id) {
        return studentRepository.findStudent(database, id).orElseThrow(() -> ApplicationException.notFound("student"));
    }

    /** STU-05: someone else's student looks like no student at all. */
    public Student findStudentFor(UUID id, CurrentUser currentUser) {
        Student student = findStudent(id);
        if (currentUser.role() == Role.LECTURER && !currentUser.requireEmployeeId().equals(student.advisorId())) {
            throw ApplicationException.notFound("student");
        }
        return hideFrom(currentUser, student);
    }

    private static Student hideFrom(CurrentUser currentUser, Student student) {
        return Access.only(Role.ACADEMIC).allows(currentUser.role()) ? student : student.withoutPrivateData();
    }

    public Student create(Student.Input input, UUID createdBy) {
        StudyProgram program = academicService.findProgram(input.studyProgramId());
        AcademicPeriod entryPeriod = academicService.findPeriod(input.entryPeriodId());
        requireRightLinks(input);
        // before the transaction, because hashing takes a while and the counter's row is locked in it
        String passwordHash = input.password() == null ? null : PasswordHasher.hash(input.password());
        UUID id = database.inTransaction(transaction -> {
            int serialNumber = studentRepository.takeNextNumber(transaction, program.id(), entryPeriod.year());
            String studentNumber = Student.numberOf(entryPeriod.year(), program.code(), serialNumber);
            UUID studentId = studentRepository.insert(transaction, studentNumber, input, createdBy, clock.now());
            if (passwordHash != null) {
                // STU-07
                User.Input account =
                        new User.Input(studentNumber, input.fullName(), Role.STUDENT, null, studentId, null);
                userRepository.insert(transaction, account, passwordHash, createdBy, clock.now());
            }
            return studentId;
        });
        return findStudent(id);
    }

    public Student update(UUID id, Student.Input input, UUID updatedBy) {
        Student student = findStudent(id);
        // STU-01
        if (!student.studyProgramId().equals(input.studyProgramId())
                || !student.entryPeriodId().equals(input.entryPeriodId())) {
            throw ApplicationException.ruleBroken("the study program and the semester of entry are in the student number");
        }
        requireRightLinks(input);
        studentRepository.update(database, id, input, updatedBy, clock.now());
        return findStudent(id);
    }

    /** STU-02 */
    private void requireRightLinks(Student.Input input) {
        if (!courseService.findCurriculum(input.curriculumId()).studyProgramId().equals(input.studyProgramId())) {
            throw ApplicationException.ruleBroken("the curriculum belongs to another study program");
        }
        if (input.advisorId() != null) {
            Lecturer advisor = employeeService.findLecturer(input.advisorId());
            if (advisor.leftOn() != null && advisor.leftOn().isBefore(clock.today())) {
                throw ApplicationException.ruleBroken(advisor.fullName() + " doesn't work here any more");
            }
        }
    }

    public Student updateContact(UUID id, Student.Contact contact, UUID updatedBy) {
        studentRepository.updateContact(database, id, contact, updatedBy, clock.now());
        return findStudent(id);
    }

    /** STU-06 */
    public Student leave(UUID id, Student.Leaving leaving, UUID updatedBy) {
        database.inTransaction(transaction -> {
            lockActive(transaction, id);
            studentRepository.leave(transaction, id, leaving, updatedBy, clock.now());
            return null;
        });
        return findStudent(id);
    }

    public List<StudentSemester> findSemesters(UUID studentId) {
        return studentRepository.findSemesters(database, studentId);
    }

    /** STU-04: a semester of leave (cuti akademik) costs nothing and isn't counted. */
    public List<StudentSemester> takeSemesterLeave(UUID studentId, UUID periodId, String reason, UUID createdBy) {
        AcademicPeriod period = academicService.findPeriod(periodId);
        if (period.term() == AcademicPeriod.Term.SHORT || period.closedAt() != null) {
            throw ApplicationException.ruleBroken("a leave is for a regular semester that isn't closed");
        }
        database.inTransaction(transaction -> {
            lockActive(transaction, studentId);
            long used = studentRepository.findSemesters(transaction, studentId).stream()
                    .filter(semester -> semester.status() == StudentSemester.Status.ON_LEAVE)
                    .count();
            int maximum = settingRepository.find(transaction).maximumLeaveSemesters();
            if (used >= maximum) {
                throw ApplicationException.ruleBroken("a student may be on leave for " + maximum + " semesters");
            }
            if (studyPlanRepository.findPlanOf(transaction, studentId, periodId).isPresent()) {
                throw ApplicationException.ruleBroken("the student already has a study plan for this semester");
            }
            Optional<Invoice> invoice = invoiceRepository.lockInvoiceOf(transaction, studentId, periodId);
            if (invoice.isPresent()) {
                if (invoice.get().status() == Invoice.Status.PAID || invoice.get().paidAmount() > 0) {
                    throw ApplicationException.ruleBroken("the student already paid for this semester");
                }
                invoiceRepository.cancel(transaction, invoice.get().id(), createdBy, clock.now());
            }
            if (!studentRepository.insertSemester(
                    transaction, studentId, periodId, StudentSemester.Status.ON_LEAVE, reason, createdBy, clock.now())) {
                throw ApplicationException.ruleBroken("the student already has a status in this semester");
            }
            return null;
        });
        return findSemesters(studentId);
    }

    /** FEE-04: the event invoice.paid makes the student active in the semester. */
    public void register(SqlSession transaction, Event event) {
        Invoice invoice = invoiceRepository.findInvoice(transaction, event.recordId())
                .orElseThrow(() -> new IllegalStateException("no invoice " + event.recordId()));
        studentRepository.insertSemester(
                transaction, invoice.studentId(), invoice.periodId(), StudentSemester.Status.ACTIVE, null, null,
                clock.now());
    }

    private Student lockActive(SqlSession transaction, UUID id) {
        Student student = studentRepository.lockStudent(transaction, id)
                .orElseThrow(() -> ApplicationException.notFound("student"));
        if (student.status() != Student.Status.ACTIVE) {
            throw ApplicationException.ruleBroken("the student is " + student.status().value().replace('_', ' '));
        }
        return student;
    }
}
