package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.Course;
import com.roysitumorang.siakad.models.CourseClass;
import com.roysitumorang.siakad.models.CreditLimit;
import com.roysitumorang.siakad.models.CurrentUser;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.Student;
import com.roysitumorang.siakad.models.StudentSemester;
import com.roysitumorang.siakad.models.StudyPlan;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import com.roysitumorang.siakad.repositories.StudentRepository;
import com.roysitumorang.siakad.repositories.StudyPlanRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Study plans (KRS). Rules: docs/specs/10-study-plans.md. */
public final class StudyPlanService {
    private final Database database;
    private final StudyPlanRepository studyPlanRepository;
    private final StudentRepository studentRepository;
    private final SettingRepository settingRepository;
    private final AcademicService academicService;
    private final CourseService courseService;
    private final ClassService classService;
    private final StudentService studentService;
    private final ResultService resultService;
    private final CampusClock clock;

    public StudyPlanService(
            Database database,
            StudyPlanRepository studyPlanRepository,
            StudentRepository studentRepository,
            SettingRepository settingRepository,
            AcademicService academicService,
            CourseService courseService,
            ClassService classService,
            StudentService studentService,
            ResultService resultService,
            CampusClock clock) {
        this.database = database;
        this.studyPlanRepository = studyPlanRepository;
        this.studentRepository = studentRepository;
        this.settingRepository = settingRepository;
        this.academicService = academicService;
        this.courseService = courseService;
        this.classService = classService;
        this.studentService = studentService;
        this.resultService = resultService;
        this.clock = clock;
    }

    /** KRS-08: students see their own, lecturers those of their advisees. */
    public Page<StudyPlan> findPlans(StudyPlan.Filter filter, CurrentUser currentUser, PageRequest page) {
        StudyPlan.Filter allowed = switch (currentUser.role()) {
            case STUDENT -> new StudyPlan.Filter(
                    filter.periodId(), filter.status(), null, currentUser.requireStudentId());
            case LECTURER -> new StudyPlan.Filter(
                    filter.periodId(), filter.status(), currentUser.requireEmployeeId(), filter.studentId());
            default -> filter;
        };
        return studyPlanRepository.findPlans(database, allowed, page);
    }

    public StudyPlan findPlanFor(UUID id, CurrentUser currentUser) {
        StudyPlan plan = findPlan(database, id);
        requireAccess(plan, currentUser);
        return plan;
    }

    private StudyPlan findPlan(SqlSession session, UUID id) {
        return studyPlanRepository.findPlan(session, id)
                .orElseThrow(() -> ApplicationException.notFound("study plan"));
    }

    /** KRS-08: someone else's plan looks like none at all. Answers the plan without its classes. */
    private StudyPlan findOwnPlan(UUID id, CurrentUser currentUser) {
        StudyPlan plan = findPlanOnly(database, id);
        requireAccess(plan, currentUser);
        return plan;
    }

    private StudyPlan findPlanOnly(SqlSession session, UUID id) {
        return studyPlanRepository.findPlanOnly(session, id)
                .orElseThrow(() -> ApplicationException.notFound("study plan"));
    }

    private static void requireAccess(StudyPlan plan, CurrentUser currentUser) {
        boolean isAllowed = switch (currentUser.role()) {
            case STUDENT -> plan.studentId().equals(currentUser.studentId());
            case LECTURER -> currentUser.requireEmployeeId().equals(plan.advisorId());
            default -> true;
        };
        if (!isAllowed) {
            throw ApplicationException.notFound("study plan");
        }
    }

    /** @param studentId for the academic office; a student always opens their own */
    public StudyPlan create(UUID periodId, UUID studentId, CurrentUser currentUser) {
        UUID ownerId = currentUser.role() == Role.STUDENT ? currentUser.requireStudentId() : studentId;
        if (ownerId == null) {
            throw ApplicationException.invalidRequest("student_id: is required");
        }
        AcademicPeriod period = academicService.findPeriod(periodId);
        requireOpen(period, currentUser);
        studentService.findStudent(ownerId);
        UUID id = database.inTransaction(transaction -> {
            Student student = studentRepository.lockStudent(transaction, ownerId).orElseThrow();
            if (student.status() != Student.Status.ACTIVE) {
                throw ApplicationException.ruleBroken("the student doesn't study here any more");
            }
            if (period.term() == AcademicPeriod.Term.SHORT) {
                // no tuition for a short term, so nothing else makes the student active in it
                studentRepository.insertSemester(
                        transaction, ownerId, periodId, StudentSemester.Status.ACTIVE, null, currentUser.id(),
                        clock.now());
            }
            int maximumCredits = findMaximumCredits(transaction, ownerId, period);
            return studyPlanRepository.insert(
                    transaction, ownerId, periodId, maximumCredits, currentUser.id(), clock.now());
        });
        return findPlan(database, id);
    }

    /** KRS-01: students keep to the days of the plan; the academic office helps those who are late. */
    private void requireOpen(AcademicPeriod period, CurrentUser currentUser) {
        if (period.closedAt() != null) {
            throw ApplicationException.ruleBroken("the semester is closed");
        }
        if (currentUser.role() == Role.STUDENT && !period.isPlanOpenOn(clock.today())) {
            throw ApplicationException.ruleBroken(
                    "study plans are open from " + period.planStartsOn() + " to " + period.planEndsOn());
        }
    }

    /** KRS-02 */
    private int findMaximumCredits(SqlSession session, UUID studentId, AcademicPeriod period) {
        StudentSemester semester = studentRepository.findSemester(session, studentId, period.id())
                .filter(found -> found.status() == StudentSemester.Status.ACTIVE)
                .orElseThrow(() -> ApplicationException.ruleBroken(
                        "the student isn't registered in this semester; the tuition must be paid first"));
        return CreditLimit.of(
                period.term(),
                semester.semesterNumber(),
                studentRepository.findLastGpa(session, studentId, period.id()).orElse(null),
                settingRepository.findCreditLimits(session),
                settingRepository.find(session));
    }

    public StudyPlan addClass(UUID planId, UUID classId, CurrentUser currentUser) {
        StudyPlan plan = findOwnPlan(planId, currentUser);
        AcademicPeriod period = academicService.findPeriod(plan.periodId());
        requireOpen(period, currentUser);
        CourseClass courseClass = classService.findClass(classId);
        Course course = courseService.findCourse(courseClass.courseId());
        if (!courseClass.periodId().equals(period.id())) {
            throw ApplicationException.ruleBroken("the class is in another semester");
        }
        if (courseClass.gradedAt() != null) {
            throw ApplicationException.ruleBroken("the grades of the class are already published");
        }
        // KRS-05: spares the rest for a class that is full already; the seat itself is taken below
        if (courseClass.enrolledCount() >= courseClass.capacity()) {
            throw ApplicationException.ruleBroken("the class is full");
        }
        if (!studyPlanRepository.isInCurriculum(database, plan.studentId(), course.id())) {
            throw ApplicationException.ruleBroken(course.code() + " isn't in the student's curriculum");
        }
        requirePrerequisites(course, plan.studentId());
        database.inTransaction(transaction -> {
            StudyPlan locked = lockDraft(transaction, planId);
            int maximumCredits = findMaximumCredits(transaction, plan.studentId(), period);
            if (locked.credits() + course.credits() > maximumCredits) {
                throw ApplicationException.ruleBroken("the plan would have " + (locked.credits() + course.credits())
                        + " credits, and " + maximumCredits + " are allowed");
            }
            if (locked.maximumCredits() != maximumCredits) {
                studyPlanRepository.updateMaximumCredits(transaction, planId, maximumCredits);
            }
            studyPlanRepository.insertEnrollment(transaction, planId, classId, course.id(), clock.now());
            studyPlanRepository.addSeats(transaction, classId, 1);
            // after taking the seat, because from then on the timetable of the class can't change any more (CLS-05)
            studyPlanRepository.findClash(transaction, planId, classId).ifPresent(clash -> {
                throw ApplicationException.ruleBroken("the class meets at the same time as " + clash);
            });
            return null;
        });
        return findPlan(database, planId);
    }

    /** KRS-03 */
    private void requirePrerequisites(Course course, UUID studentId) {
        if (course.prerequisiteIds().isEmpty()) {
            return;
        }
        Set<UUID> passed = resultService.findPassedCourseIds(database, studentId);
        List<String> missing = course.prerequisiteIds().stream()
                .filter(id -> !passed.contains(id))
                .map(id -> courseService.findCourse(id).code())
                .toList();
        if (!missing.isEmpty()) {
            throw ApplicationException.ruleBroken(
                    course.code() + " needs a pass in " + String.join(", ", missing) + " first");
        }
    }

    public StudyPlan removeClass(UUID enrollmentId, CurrentUser currentUser) {
        StudyPlan.Enrollment enrollment = studyPlanRepository.findEnrollment(database, enrollmentId)
                .orElseThrow(() -> ApplicationException.notFound("class in a study plan"));
        StudyPlan plan = findOwnPlan(enrollment.studyPlanId(), currentUser);
        requireOpen(academicService.findPeriod(plan.periodId()), currentUser);
        database.inTransaction(transaction -> {
            lockDraft(transaction, plan.id());
            // two requests may remove it at once; the seat is given back once
            if (studyPlanRepository.findEnrollment(transaction, enrollmentId).isEmpty()) {
                throw ApplicationException.notFound("class in a study plan");
            }
            if (studyPlanRepository.isInUse(transaction, enrollmentId)) {
                throw ApplicationException.ruleBroken("the student already has an attendance or a score in the class");
            }
            studyPlanRepository.deleteEnrollment(transaction, enrollmentId);
            studyPlanRepository.addSeats(transaction, enrollment.classId(), -1);
            return null;
        });
        return findPlan(database, plan.id());
    }

    private StudyPlan lockDraft(SqlSession transaction, UUID planId) {
        return lock(transaction, planId, StudyPlan.Status.DRAFT);
    }

    private StudyPlan lock(SqlSession transaction, UUID planId, StudyPlan.Status... expected) {
        studyPlanRepository.lockPlan(transaction, planId);
        StudyPlan plan = findPlanOnly(transaction, planId);
        if (!List.of(expected).contains(plan.status())) {
            throw ApplicationException.ruleBroken("the study plan is " + plan.status().value());
        }
        return plan;
    }

    public StudyPlan submit(UUID id, CurrentUser currentUser) {
        StudyPlan plan = findOwnPlan(id, currentUser);
        requireOpen(academicService.findPeriod(plan.periodId()), currentUser);
        database.inTransaction(transaction -> {
            if (lockDraft(transaction, id).credits() == 0) {
                throw ApplicationException.ruleBroken("the study plan has no classes");
            }
            studyPlanRepository.submit(transaction, id, currentUser.id(), clock.now());
            return null;
        });
        return findPlan(database, id);
    }

    /** KRS-07: by the advisor, or by the academic office for them. */
    public StudyPlan approve(UUID id, CurrentUser currentUser) {
        findOwnPlan(id, currentUser);
        database.inTransaction(transaction -> {
            lock(transaction, id, StudyPlan.Status.SUBMITTED);
            requireUngraded(transaction, id);
            studyPlanRepository.decide(
                    transaction, id, StudyPlan.Status.APPROVED, null, currentUser.id(), clock.now());
            return null;
        });
        return findPlan(database, id);
    }

    /** KRS-07: back to draft, with the reason. Only the academic office reopens a plan that was approved. */
    public StudyPlan sendBack(UUID id, String note, CurrentUser currentUser) {
        findOwnPlan(id, currentUser);
        StudyPlan.Status[] expected = currentUser.role() == Role.LECTURER
                ? new StudyPlan.Status[] {StudyPlan.Status.SUBMITTED}
                : new StudyPlan.Status[] {StudyPlan.Status.SUBMITTED, StudyPlan.Status.APPROVED};
        database.inTransaction(transaction -> {
            lock(transaction, id, expected);
            requireUngraded(transaction, id);
            studyPlanRepository.decide(transaction, id, StudyPlan.Status.DRAFT, note, currentUser.id(), clock.now());
            return null;
        });
        return findPlan(database, id);
    }

    private void requireUngraded(SqlSession transaction, UUID planId) {
        if (studyPlanRepository.hasGradedClass(transaction, planId)) {
            throw ApplicationException.ruleBroken("the grades of a class in the plan are already published");
        }
    }
}
