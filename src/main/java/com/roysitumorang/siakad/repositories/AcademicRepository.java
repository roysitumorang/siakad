package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.Faculty;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Room;
import com.roysitumorang.siakad.models.StudyProgram;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables faculties, study_programs, rooms and academic_periods. */
public final class AcademicRepository {
    private static final String FACULTY_COLUMNS = """
            faculties.id, faculties.code, faculties.name, faculties.dean_id, employees.full_name AS dean_name
            , faculties.created_at, faculties.updated_at""";
    private static final String FACULTY_JOINS = "LEFT JOIN employees ON employees.id = faculties.dean_id";
    private static final PageQuery FACULTY_PAGE =
            new PageQuery("faculties", FACULTY_COLUMNS, FACULTY_JOINS, "faculties.name, faculties.id");
    private static final String PROGRAM_COLUMNS = """
            study_programs.id, study_programs.faculty_id, faculties.name AS faculty_name, study_programs.code
            , study_programs.name, study_programs.degree, study_programs.head_id, employees.full_name AS head_name
            , study_programs.required_credits, study_programs.minimum_gpa, study_programs.normal_semesters
            , study_programs.accreditation, study_programs.accreditation_expires_on, study_programs.created_at
            , study_programs.updated_at""";
    private static final String PROGRAM_JOINS = """
            JOIN faculties ON faculties.id = study_programs.faculty_id
            LEFT JOIN employees ON employees.id = study_programs.head_id""";
    private static final PageQuery PROGRAM_PAGE =
            new PageQuery("study_programs", PROGRAM_COLUMNS, PROGRAM_JOINS, "study_programs.name, study_programs.id");
    private static final String ROOM_COLUMNS =
            "rooms.id, rooms.code, rooms.building, rooms.capacity, rooms.created_at, rooms.updated_at";
    private static final PageQuery ROOM_PAGE = new PageQuery("rooms", ROOM_COLUMNS, "", "rooms.code, rooms.id");
    private static final String PERIOD_COLUMNS = """
            academic_periods.id, academic_periods.year, academic_periods.term, academic_periods.code
            , academic_periods.starts_on, academic_periods.ends_on, academic_periods.plan_starts_on
            , academic_periods.plan_ends_on, academic_periods.grading_ends_on, academic_periods.closed_at
            , academic_periods.created_at, academic_periods.updated_at""";
    private static final PageQuery PERIOD_PAGE =
            new PageQuery("academic_periods", PERIOD_COLUMNS, "", "academic_periods.starts_on DESC, academic_periods.id");

    // faculties

    public Page<Faculty> findFaculties(SqlSession session, String keyword, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .add("faculties.deleted_at IS NULL")
                .addKeyword("faculties.name", keyword);
        return FACULTY_PAGE.find(session, conditions, page, AcademicRepository::mapFaculty);
    }

    public Optional<Faculty> findFaculty(SqlSession session, UUID id) {
        return session.findOne(
                AcademicRepository::mapFaculty,
                "SELECT " + FACULTY_COLUMNS + " FROM faculties " + FACULTY_JOINS
                        + " WHERE faculties.id = $1 AND faculties.deleted_at IS NULL",
                id);
    }

    public UUID insertFaculty(SqlSession session, Faculty.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO faculties (code, name, dean_id, created_by, created_at, updated_by, updated_at)
                VALUES ($1, $2, $3, $4, $5, $4, $5)
                RETURNING id""",
                input.code(), input.name(), input.deanId(), createdBy, now);
    }

    public void updateFaculty(SqlSession session, UUID id, Faculty.Input input, UUID updatedBy, Instant now) {
        session.execute(
                "UPDATE faculties SET code = $1, name = $2, dean_id = $3, updated_by = $4, updated_at = $5 WHERE id = $6",
                input.code(), input.name(), input.deanId(), updatedBy, now, id);
    }

    public void deleteFaculty(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "faculties", "faculty", id, deletedBy, now);
    }

    // study programs

    public Page<StudyProgram> findPrograms(SqlSession session, StudyProgram.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .add("study_programs.deleted_at IS NULL")
                .addIfPresent("study_programs.faculty_id = ?", filter.facultyId())
                .addKeyword("study_programs.name", filter.keyword());
        return PROGRAM_PAGE.find(session, conditions, page, AcademicRepository::mapProgram);
    }

    public Optional<StudyProgram> findProgram(SqlSession session, UUID id) {
        return session.findOne(
                AcademicRepository::mapProgram,
                "SELECT " + PROGRAM_COLUMNS + " FROM study_programs " + PROGRAM_JOINS
                        + " WHERE study_programs.id = $1 AND study_programs.deleted_at IS NULL",
                id);
    }

    /** The accreditations that end on or before {@code date}. */
    public List<StudyProgram> findExpiringAccreditations(SqlSession session, LocalDate date) {
        return session.findAll(
                AcademicRepository::mapProgram,
                "SELECT " + PROGRAM_COLUMNS + " FROM study_programs " + PROGRAM_JOINS + """
                 WHERE study_programs.accreditation_expires_on <= $1 AND study_programs.deleted_at IS NULL
                ORDER BY study_programs.accreditation_expires_on, study_programs.id""",
                date);
    }

    public UUID insertProgram(SqlSession session, StudyProgram.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO study_programs (
                    faculty_id, code, name, degree, head_id, required_credits, minimum_gpa, normal_semesters
                    , accreditation, accreditation_expires_on, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $11, $12)
                RETURNING id""",
                input.facultyId(), input.code(), input.name(), input.degree(), input.headId(), input.requiredCredits(),
                input.minimumGpa(), input.normalSemesters(), input.accreditation(), input.accreditationExpiresOn(),
                createdBy, now);
    }

    public void updateProgram(SqlSession session, UUID id, StudyProgram.Input input, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE study_programs SET
                    faculty_id = $1, code = $2, name = $3, degree = $4, head_id = $5, required_credits = $6
                    , minimum_gpa = $7, normal_semesters = $8, accreditation = $9, accreditation_expires_on = $10
                    , updated_by = $11, updated_at = $12
                WHERE id = $13""",
                input.facultyId(), input.code(), input.name(), input.degree(), input.headId(), input.requiredCredits(),
                input.minimumGpa(), input.normalSemesters(), input.accreditation(), input.accreditationExpiresOn(),
                updatedBy, now, id);
    }

    public void deleteProgram(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "study_programs", "study program", id, deletedBy, now);
    }

    public boolean hasPrograms(SqlSession session, UUID facultyId) {
        return session.findOne(
                row -> true,
                "SELECT id FROM study_programs WHERE faculty_id = $1 AND deleted_at IS NULL LIMIT 1",
                facultyId).isPresent();
    }

    public boolean hasActiveStudents(SqlSession session, UUID programId) {
        return session.findOne(
                row -> true,
                "SELECT id FROM students WHERE study_program_id = $1 AND status = 'active' LIMIT 1",
                programId).isPresent();
    }

    // rooms

    public Page<Room> findRooms(SqlSession session, String keyword, PageRequest page) {
        SqlConditions conditions =
                new SqlConditions().add("rooms.deleted_at IS NULL").addKeyword("rooms.code", keyword);
        return ROOM_PAGE.find(session, conditions, page, AcademicRepository::mapRoom);
    }

    public Optional<Room> findRoom(SqlSession session, UUID id) {
        return session.findOne(
                AcademicRepository::mapRoom,
                "SELECT " + ROOM_COLUMNS + " FROM rooms WHERE id = $1 AND deleted_at IS NULL",
                id);
    }

    public Room insertRoom(SqlSession session, Room.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                AcademicRepository::mapRoom,
                """
                INSERT INTO rooms (code, building, capacity, created_by, created_at, updated_by, updated_at)
                VALUES ($1, $2, $3, $4, $5, $4, $5)
                RETURNING """ + " " + ROOM_COLUMNS,
                input.code(), input.building(), input.capacity(), createdBy, now);
    }

    public Optional<Room> updateRoom(SqlSession session, UUID id, Room.Input input, UUID updatedBy, Instant now) {
        return session.findOne(
                AcademicRepository::mapRoom,
                """
                UPDATE rooms SET code = $1, building = $2, capacity = $3, updated_by = $4, updated_at = $5
                WHERE id = $6 AND deleted_at IS NULL
                RETURNING """ + " " + ROOM_COLUMNS,
                input.code(), input.building(), input.capacity(), updatedBy, now, id);
    }

    public void deleteRoom(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "rooms", "room", id, deletedBy, now);
    }

    /** True when a class of a semester that isn't closed meets in the room. */
    public boolean isRoomInUse(SqlSession session, UUID roomId) {
        return session.findOne(
                row -> true,
                """
                SELECT class_meetings.id
                FROM class_meetings
                JOIN academic_periods ON academic_periods.id = class_meetings.period_id
                WHERE class_meetings.room_id = $1 AND academic_periods.closed_at IS NULL
                LIMIT 1""",
                roomId).isPresent();
    }

    // semesters

    public Page<AcademicPeriod> findPeriods(SqlSession session, PageRequest page) {
        return PERIOD_PAGE.find(session, new SqlConditions(), page, AcademicRepository::mapPeriod);
    }

    public Optional<AcademicPeriod> findPeriod(SqlSession session, UUID id) {
        return findPeriodWhere(session, "id = $1", id);
    }

    public Optional<AcademicPeriod> lockPeriod(SqlSession session, UUID id) {
        return findPeriodWhere(session, "id = $1 FOR UPDATE", id);
    }

    public Optional<AcademicPeriod> findPeriodOn(SqlSession session, LocalDate date) {
        return findPeriodWhere(session, "daterange(starts_on, ends_on, '[]') @> $1::date", date);
    }

    private static Optional<AcademicPeriod> findPeriodWhere(SqlSession session, String condition, Object parameter) {
        return session.findOne(
                AcademicRepository::mapPeriod,
                "SELECT " + PERIOD_COLUMNS + " FROM academic_periods WHERE " + condition,
                parameter);
    }

    public AcademicPeriod insertPeriod(SqlSession session, AcademicPeriod.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                AcademicRepository::mapPeriod,
                """
                INSERT INTO academic_periods (
                    year, term, starts_on, ends_on, plan_starts_on, plan_ends_on, grading_ends_on
                    , created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $8, $9)
                RETURNING """ + " " + PERIOD_COLUMNS,
                input.year(), input.term(), input.startsOn(), input.endsOn(), input.planStartsOn(), input.planEndsOn(),
                input.gradingEndsOn(), createdBy, now);
    }

    /** The year and the term stay, because classes, invoices and results belong to them. */
    public AcademicPeriod updatePeriodDates(
            SqlSession session, UUID id, AcademicPeriod.Input input, UUID updatedBy, Instant now) {
        return session.findExactlyOne(
                AcademicRepository::mapPeriod,
                """
                UPDATE academic_periods SET
                    starts_on = $1, ends_on = $2, plan_starts_on = $3, plan_ends_on = $4, grading_ends_on = $5
                    , updated_by = $6, updated_at = $7
                WHERE id = $8
                RETURNING """ + " " + PERIOD_COLUMNS,
                input.startsOn(), input.endsOn(), input.planStartsOn(), input.planEndsOn(), input.gradingEndsOn(),
                updatedBy, now, id);
    }

    public void closePeriod(SqlSession session, UUID id, UUID closedBy, Instant now) {
        session.execute(
                "UPDATE academic_periods SET closed_at = $1, updated_by = $2, updated_at = $1 WHERE id = $3",
                now, closedBy, id);
    }

    /** The classes with students that aren't graded, by the name people know them by: "IF101 A". */
    public List<UngradedClass> findUngradedClasses(SqlSession session, UUID periodId) {
        return session.findAll(
                AcademicRepository::mapUngraded, UNGRADED + " AND classes.period_id = $1 ORDER BY classes.id", periodId);
    }

    /** The same for every semester whose last day for grades is before {@code date}. */
    public List<UngradedClass> findLateClasses(SqlSession session, LocalDate date) {
        return session.findAll(
                AcademicRepository::mapUngraded,
                UNGRADED + " AND academic_periods.closed_at IS NULL AND academic_periods.grading_ends_on < $1"
                        + " ORDER BY classes.id",
                date);
    }

    public record UngradedClass(UUID id, String name, String periodCode, LocalDate gradingEndsOn) {
    }

    private static final String UNGRADED = """
            SELECT classes.id, courses.code || ' ' || classes.name AS name, academic_periods.code
                , academic_periods.grading_ends_on
            FROM classes
            JOIN courses ON courses.id = classes.course_id
            JOIN academic_periods ON academic_periods.id = classes.period_id
            WHERE classes.graded_at IS NULL
                AND EXISTS (
                    SELECT 1
                    FROM enrollments
                    JOIN study_plans ON study_plans.id = enrollments.study_plan_id
                    WHERE enrollments.class_id = classes.id AND study_plans.status = 'approved'
                )""";

    private static UngradedClass mapUngraded(ResultRow row) {
        return new UngradedClass(row.uuid("id"), row.text("name"), row.text("code"), row.date("grading_ends_on"));
    }

    private static Faculty mapFaculty(ResultRow row) {
        return new Faculty(
                row.uuid("id"),
                row.text("code"),
                row.text("name"),
                row.uuid("dean_id"),
                row.text("dean_name"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static StudyProgram mapProgram(ResultRow row) {
        return new StudyProgram(
                row.uuid("id"),
                row.uuid("faculty_id"),
                row.text("faculty_name"),
                row.text("code"),
                row.text("name"),
                row.choice("degree", StudyProgram.Degree.class),
                row.uuid("head_id"),
                row.text("head_name"),
                row.integer("required_credits"),
                row.decimal("minimum_gpa"),
                row.integer("normal_semesters"),
                row.choice("accreditation", StudyProgram.Accreditation.class),
                row.date("accreditation_expires_on"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static Room mapRoom(ResultRow row) {
        return new Room(
                row.uuid("id"),
                row.text("code"),
                row.text("building"),
                row.integer("capacity"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static AcademicPeriod mapPeriod(ResultRow row) {
        return new AcademicPeriod(
                row.uuid("id"),
                row.integer("year"),
                row.choice("term", AcademicPeriod.Term.class),
                row.text("code"),
                row.date("starts_on"),
                row.date("ends_on"),
                row.date("plan_starts_on"),
                row.date("plan_ends_on"),
                row.date("grading_ends_on"),
                row.time("closed_at"),
                row.time("created_at"),
                row.time("updated_at"));
    }
}
