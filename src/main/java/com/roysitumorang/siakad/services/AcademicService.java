package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.Faculty;
import com.roysitumorang.siakad.models.Notification;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.Room;
import com.roysitumorang.siakad.models.StudyProgram;
import com.roysitumorang.siakad.repositories.AcademicRepository;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.InvoiceRepository;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import com.roysitumorang.siakad.repositories.StudentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Faculties, study programs, rooms and semesters. Rules: docs/specs/03-academic-structure.md. */
public final class AcademicService {
    private final Database database;
    private final AcademicRepository academicRepository;
    private final StudentRepository studentRepository;
    private final InvoiceRepository invoiceRepository;
    private final SettingRepository settingRepository;
    private final EmployeeService employeeService;
    private final NotificationService notificationService;
    private final CampusClock clock;

    public AcademicService(
            Database database,
            AcademicRepository academicRepository,
            StudentRepository studentRepository,
            InvoiceRepository invoiceRepository,
            SettingRepository settingRepository,
            EmployeeService employeeService,
            NotificationService notificationService,
            CampusClock clock) {
        this.database = database;
        this.academicRepository = academicRepository;
        this.studentRepository = studentRepository;
        this.invoiceRepository = invoiceRepository;
        this.settingRepository = settingRepository;
        this.employeeService = employeeService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    public Page<Faculty> findFaculties(String keyword, PageRequest page) {
        return academicRepository.findFaculties(database, keyword, page);
    }

    public Faculty findFaculty(UUID id) {
        return academicRepository.findFaculty(database, id).orElseThrow(() -> ApplicationException.notFound("faculty"));
    }

    public Faculty createFaculty(Faculty.Input input, UUID createdBy) {
        requireEmployee(input.deanId());
        return findFaculty(academicRepository.insertFaculty(database, input, createdBy, clock.now()));
    }

    public Faculty updateFaculty(UUID id, Faculty.Input input, UUID updatedBy) {
        findFaculty(id);
        requireEmployee(input.deanId());
        academicRepository.updateFaculty(database, id, input, updatedBy, clock.now());
        return findFaculty(id);
    }

    public void deleteFaculty(UUID id, UUID deletedBy) {
        if (academicRepository.hasPrograms(database, id)) {
            throw ApplicationException.ruleBroken("the faculty still has study programs");
        }
        academicRepository.deleteFaculty(database, id, deletedBy, clock.now());
    }

    public Page<StudyProgram> findPrograms(StudyProgram.Filter filter, PageRequest page) {
        return academicRepository.findPrograms(database, filter, page);
    }

    public StudyProgram findProgram(UUID id) {
        return academicRepository.findProgram(database, id)
                .orElseThrow(() -> ApplicationException.notFound("study program"));
    }

    public StudyProgram createProgram(StudyProgram.Input input, UUID createdBy) {
        findFaculty(input.facultyId());
        requireEmployee(input.headId());
        return findProgram(academicRepository.insertProgram(database, input, createdBy, clock.now()));
    }

    /** ACD-01: a new code is for new students; the numbers that were given out stay. */
    public StudyProgram updateProgram(UUID id, StudyProgram.Input input, UUID updatedBy) {
        findProgram(id);
        findFaculty(input.facultyId());
        requireEmployee(input.headId());
        academicRepository.updateProgram(database, id, input, updatedBy, clock.now());
        return findProgram(id);
    }

    public void deleteProgram(UUID id, UUID deletedBy) {
        if (academicRepository.hasActiveStudents(database, id)) {
            throw ApplicationException.ruleBroken("the study program still has active students");
        }
        academicRepository.deleteProgram(database, id, deletedBy, clock.now());
    }

    private void requireEmployee(UUID id) {
        if (id != null) {
            employeeService.findEmployee(id);
        }
    }

    public Page<Room> findRooms(String keyword, PageRequest page) {
        return academicRepository.findRooms(database, keyword, page);
    }

    public Room createRoom(Room.Input input, UUID createdBy) {
        return academicRepository.insertRoom(database, input, createdBy, clock.now());
    }

    public Room updateRoom(UUID id, Room.Input input, UUID updatedBy) {
        return academicRepository.updateRoom(database, id, input, updatedBy, clock.now())
                .orElseThrow(() -> ApplicationException.notFound("room"));
    }

    public void deleteRoom(UUID id, UUID deletedBy) {
        if (academicRepository.isRoomInUse(database, id)) {
            throw ApplicationException.ruleBroken("a class still meets in the room");
        }
        academicRepository.deleteRoom(database, id, deletedBy, clock.now());
    }

    public Page<AcademicPeriod> findPeriods(PageRequest page) {
        return academicRepository.findPeriods(database, page);
    }

    public AcademicPeriod findPeriod(UUID id) {
        return academicRepository.findPeriod(database, id).orElseThrow(() -> ApplicationException.notFound("semester"));
    }

    public AcademicPeriod findCurrentPeriod() {
        return academicRepository.findPeriodOn(database, clock.today())
                .orElseThrow(() -> ApplicationException.notFound("a semester of today"));
    }

    public AcademicPeriod createPeriod(AcademicPeriod.Input input, UUID createdBy) {
        return academicRepository.insertPeriod(database, input, createdBy, clock.now());
    }

    /** ACD-05: moves the dates. */
    public AcademicPeriod updatePeriod(UUID id, AcademicPeriod.Input input, UUID updatedBy) {
        return database.inTransaction(transaction -> {
            AcademicPeriod period = lockOpenPeriod(transaction, id);
            if (period.year() != input.year() || period.term() != input.term()) {
                throw ApplicationException.ruleBroken("the year and the term of a semester can't change");
            }
            return academicRepository.updatePeriodDates(transaction, id, input, updatedBy, clock.now());
        });
    }

    /**
     * ACD-06: ends a semester. Whoever didn't register becomes inactive in it, and their unpaid invoices are cancelled.
     */
    public AcademicPeriod closePeriod(UUID id, UUID closedBy) {
        database.inTransaction(transaction -> {
            AcademicPeriod period = lockOpenPeriod(transaction, id);
            if (!clock.today().isAfter(period.endsOn())) {
                throw ApplicationException.ruleBroken("the semester runs until " + period.endsOn());
            }
            List<AcademicRepository.UngradedClass> ungraded = academicRepository.findUngradedClasses(transaction, id);
            if (!ungraded.isEmpty()) {
                throw ApplicationException.ruleBroken(
                        ungraded.size() + " classes aren't graded yet, " + ungraded.getFirst().name() + " for one");
            }
            if (period.term() != AcademicPeriod.Term.SHORT) {
                studentRepository.insertInactiveSemesters(transaction, period, closedBy, clock.now());
                invoiceRepository.cancelUntouched(transaction, id, closedBy, clock.now());
            }
            academicRepository.closePeriod(transaction, id, closedBy, clock.now());
            return null;
        });
        return findPeriod(id);
    }

    private AcademicPeriod lockOpenPeriod(SqlSession transaction, UUID id) {
        AcademicPeriod period = academicRepository.lockPeriod(transaction, id)
                .orElseThrow(() -> ApplicationException.notFound("semester"));
        if (period.closedAt() != null) {
            throw ApplicationException.ruleBroken("the semester is closed");
        }
        return period;
    }

    /** NTF-01: runs every day. */
    public void remindExpiringAccreditations() {
        LocalDate until = clock.today().plusDays(settingRepository.find(database).reminderDays());
        for (StudyProgram program : academicRepository.findExpiringAccreditations(database, until)) {
            notificationService.notifyOnce(database, new Notification.Input(
                    Role.ACADEMIC,
                    Notification.Kind.ACCREDITATION_EXPIRING,
                    "The accreditation of " + program.name() + " expires",
                    "The accreditation of " + program.name() + " expires on " + program.accreditationExpiresOn() + ".",
                    program.id(),
                    program.accreditationExpiresOn().toString()));
        }
    }

    /** NTF-01: runs every day. */
    public void remindLateGrades() {
        for (AcademicRepository.UngradedClass late : academicRepository.findLateClasses(database, clock.today())) {
            notificationService.notifyOnce(database, new Notification.Input(
                    Role.ACADEMIC,
                    Notification.Kind.GRADES_LATE,
                    "The grades of " + late.name() + " are late",
                    "The grades of " + late.name() + " (" + late.periodCode() + ") were due on "
                            + late.gradingEndsOn() + ".",
                    late.id(),
                    late.gradingEndsOn().toString()));
        }
    }
}
