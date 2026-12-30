package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.ClassSession;
import com.roysitumorang.siakad.models.CourseClass;
import com.roysitumorang.siakad.models.CurrentUser;
import com.roysitumorang.siakad.models.Lecturer;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.Room;
import com.roysitumorang.siakad.repositories.AcademicRepository;
import com.roysitumorang.siakad.repositories.ClassRepository;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.SqlSession;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Classes, their timetable and their sessions. Rules: docs/specs/09-classes.md. */
public final class ClassService {
    private final Database database;
    private final ClassRepository classRepository;
    private final AcademicRepository academicRepository;
    private final AcademicService academicService;
    private final CourseService courseService;
    private final EmployeeService employeeService;
    private final CampusClock clock;

    public ClassService(
            Database database,
            ClassRepository classRepository,
            AcademicRepository academicRepository,
            AcademicService academicService,
            CourseService courseService,
            EmployeeService employeeService,
            CampusClock clock) {
        this.database = database;
        this.classRepository = classRepository;
        this.academicRepository = academicRepository;
        this.academicService = academicService;
        this.courseService = courseService;
        this.employeeService = employeeService;
        this.clock = clock;
    }

    public Page<CourseClass> findClasses(CourseClass.Filter filter, PageRequest page) {
        return classRepository.findClasses(database, filter, page);
    }

    public CourseClass findClass(UUID id) {
        return classRepository.findClass(database, id).orElseThrow(() -> ApplicationException.notFound("class"));
    }

    public CourseClass create(CourseClass.Input input, UUID createdBy) {
        requireRightInput(input);
        UUID id = database.inTransaction(transaction -> {
            UUID classId = classRepository.insert(transaction, input, createdBy, clock.now());
            classRepository.replaceTimetable(transaction, classId, input);
            return classId;
        });
        return findClass(id);
    }

    public CourseClass update(UUID id, CourseClass.Input input, UUID updatedBy) {
        requireRightInput(input);
        database.inTransaction(transaction -> {
            CourseClass courseClass = lockUngraded(transaction, id);
            if (!courseClass.periodId().equals(input.periodId()) || !courseClass.courseId().equals(input.courseId())) {
                throw ApplicationException.ruleBroken("the semester and the course of a class can't change");
            }
            // CLS-05: students chose the class for its time
            if (courseClass.enrolledCount() > 0 && !courseClass.hasMeetings(input.meetings())) {
                throw ApplicationException.ruleBroken("the timetable can't change once students chose the class");
            }
            if (input.capacity() < courseClass.enrolledCount()) {
                throw ApplicationException.ruleBroken(courseClass.enrolledCount() + " students already chose the class");
            }
            classRepository.update(transaction, id, input, updatedBy, clock.now());
            classRepository.replaceTimetable(transaction, id, input);
            return null;
        });
        return findClass(id);
    }

    public void delete(UUID id) {
        database.inTransaction(transaction -> {
            CourseClass courseClass = lockUngraded(transaction, id);
            if (courseClass.enrolledCount() > 0 || classRepository.hasSessions(transaction, id)) {
                throw ApplicationException.ruleBroken("the class has students or sessions already");
            }
            classRepository.delete(transaction, id);
            return null;
        });
    }

    private void requireRightInput(CourseClass.Input input) {
        AcademicPeriod period = academicService.findPeriod(input.periodId());
        if (period.closedAt() != null) {
            throw ApplicationException.ruleBroken("the semester is closed");
        }
        courseService.findCourse(input.courseId());
        // CLS-01
        for (CourseClass.MeetingInput meeting : input.meetings()) {
            if (meeting.roomId() == null) {
                continue;
            }
            Room room = academicRepository.findRoom(database, meeting.roomId())
                    .orElseThrow(() -> ApplicationException.notFound("room"));
            if (room.capacity() < input.capacity()) {
                throw ApplicationException.ruleBroken("room " + room.code() + " has only " + room.capacity() + " seats");
            }
        }
        // CLS-04
        for (UUID lecturerId : input.lecturerIds()) {
            Lecturer lecturer = employeeService.findLecturer(lecturerId);
            if (lecturer.leftOn() != null && lecturer.leftOn().isBefore(period.endsOn())) {
                throw ApplicationException.ruleBroken(lecturer.fullName() + " leaves before the semester ends");
            }
        }
    }

    /** CLS-06: grades that are published fix everything about the class. */
    CourseClass lockUngraded(SqlSession transaction, UUID id) {
        CourseClass courseClass = classRepository.lockClass(transaction, id)
                .orElseThrow(() -> ApplicationException.notFound("class"));
        if (courseClass.gradedAt() != null) {
            throw ApplicationException.ruleBroken("the grades of the class are already published");
        }
        return courseClass;
    }

    /** SES-01: a lecturer works in their own classes only; to them the others don't exist. */
    public CourseClass findClassFor(UUID id, CurrentUser currentUser) {
        CourseClass courseClass = findClass(id);
        if (currentUser.role() == Role.LECTURER && !courseClass.isTaughtBy(currentUser.requireEmployeeId())) {
            throw ApplicationException.notFound("class");
        }
        return courseClass;
    }

    // sessions

    public List<ClassSession> findSessions(UUID classId, CurrentUser currentUser) {
        findClassFor(classId, currentUser);
        return classRepository.findSessions(database, classId);
    }

    public ClassSession findSession(UUID id, CurrentUser currentUser) {
        ClassSession session = classRepository.findSession(database, id)
                .orElseThrow(() -> ApplicationException.notFound("class session"));
        findClassFor(session.classId(), currentUser);
        return session;
    }

    public ClassSession createSession(UUID classId, ClassSession.Input input, CurrentUser currentUser) {
        CourseClass courseClass = findClassFor(classId, currentUser);
        // the academic office says who taught, a lecturer writes down their own sessions
        UUID lecturerId = currentUser.role() == Role.LECTURER ? currentUser.employeeId() : input.lecturerId();
        if (lecturerId == null) {
            throw ApplicationException.invalidRequest("lecturer_id: is required");
        }
        if (!courseClass.isTaughtBy(lecturerId)) {
            throw ApplicationException.ruleBroken("the lecturer doesn't teach this class");
        }
        // SES-02
        AcademicPeriod period = academicService.findPeriod(courseClass.periodId());
        if (input.heldOn().isAfter(clock.today()) || !period.contains(input.heldOn())) {
            throw ApplicationException.ruleBroken("held_on must be a day of the semester, and not in the future");
        }
        UUID id = database.inTransaction(transaction -> {
            lockUngraded(transaction, classId);
            if (classRepository.isOnLeave(transaction, lecturerId, input.heldOn())) {
                throw ApplicationException.ruleBroken("the lecturer was on leave on " + input.heldOn());
            }
            UUID sessionId = classRepository.insertSession(
                    transaction, classId, lecturerId, input, currentUser.id(), clock.now());
            savePresences(transaction, findSessionIn(transaction, sessionId), input.attendances());
            return sessionId;
        });
        return findSession(id, currentUser);
    }

    public void deleteSession(UUID id) {
        database.inTransaction(transaction -> {
            lockUngraded(transaction, findSessionIn(transaction, id).classId());
            classRepository.deleteSession(transaction, id);
            return null;
        });
    }

    public List<ClassSession.PresenceRow> findPresences(UUID sessionId, CurrentUser currentUser) {
        return classRepository.findPresences(database, findSession(sessionId, currentUser));
    }

    /** SES-03 */
    public List<ClassSession.PresenceRow> updatePresences(
            UUID sessionId, List<ClassSession.PresenceInput> presences, CurrentUser currentUser) {
        ClassSession session = findSession(sessionId, currentUser);
        database.inTransaction(transaction -> {
            lockUngraded(transaction, session.classId());
            savePresences(transaction, session, presences);
            return null;
        });
        return classRepository.findPresences(database, session);
    }

    private void savePresences(
            SqlSession transaction, ClassSession session, List<ClassSession.PresenceInput> presences) {
        if (presences.isEmpty()) {
            return;
        }
        Set<UUID> members = classRepository.findPresences(transaction, session).stream()
                .map(ClassSession.PresenceRow::enrollmentId)
                .collect(Collectors.toSet());
        if (!presences.stream().allMatch(presence -> members.contains(presence.enrollmentId()))) {
            throw ApplicationException.ruleBroken("one of the students isn't in the class, or their plan isn't approved");
        }
        classRepository.savePresences(transaction, session.id(), presences);
    }

    private ClassSession findSessionIn(SqlSession transaction, UUID id) {
        return classRepository.findSession(transaction, id)
                .orElseThrow(() -> ApplicationException.notFound("class session"));
    }
}
