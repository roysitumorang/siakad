package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.helper.Json;
import com.roysitumorang.siakad.models.ClassSession;
import com.roysitumorang.siakad.models.CourseClass;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables classes, class_lecturers, class_meetings, lecturer_schedules, class_sessions and student_attendances. */
public final class ClassRepository {
    private static final String COLUMNS = """
            classes.id, classes.period_id, academic_periods.code AS period_code, classes.course_id
            , courses.code AS course_code, courses.name AS course_name, courses.credits, classes.name
            , classes.capacity, classes.enrolled_count, classes.graded_at, classes.created_at, classes.updated_at
            , (
                SELECT jsonb_agg(
                    jsonb_build_object('id', employees.id, 'full_name', employees.full_name)
                    ORDER BY class_lecturers.position
                )::text
                FROM class_lecturers
                JOIN employees ON employees.id = class_lecturers.lecturer_id
                WHERE class_lecturers.class_id = classes.id
            ) AS lecturers
            , (
                SELECT jsonb_agg(
                    jsonb_build_object(
                        'room_id', class_meetings.room_id, 'room_code', rooms.code, 'weekday', class_meetings.weekday
                        , 'starts_at', class_meetings.starts_at, 'ends_at', class_meetings.ends_at
                    ) ORDER BY class_meetings.weekday, class_meetings.starts_at
                )::text
                FROM class_meetings
                LEFT JOIN rooms ON rooms.id = class_meetings.room_id
                WHERE class_meetings.class_id = classes.id
            ) AS meetings""";
    private static final String JOINS = """
            JOIN academic_periods ON academic_periods.id = classes.period_id
            JOIN courses ON courses.id = classes.course_id""";
    private static final PageQuery PAGE = new PageQuery("classes", COLUMNS, JOINS, "classes.id DESC");
    private static final String SESSION_COLUMNS = """
            class_sessions.id, class_sessions.class_id, class_sessions.number, class_sessions.held_on
            , class_sessions.lecturer_id, employees.full_name AS lecturer_name, class_sessions.topic
            , (
                SELECT count(*)::integer
                FROM student_attendances
                WHERE session_id = class_sessions.id AND student_attendances.status = 'present'
            ) AS present_count, class_sessions.created_at, class_sessions.updated_at""";
    private static final String SESSION_JOINS = "JOIN employees ON employees.id = class_sessions.lecturer_id";

    public Page<CourseClass> findClasses(SqlSession session, CourseClass.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .addIfPresent("classes.period_id = ?", filter.periodId())
                .addIfPresent("classes.course_id = ?", filter.courseId())
                .addIfPresent(
                        "classes.id IN (SELECT class_id FROM class_lecturers WHERE lecturer_id = ?)",
                        filter.lecturerId());
        return PAGE.find(session, conditions, page, ClassRepository::map);
    }

    public Optional<CourseClass> findClass(SqlSession session, UUID id) {
        return session.findOne(
                ClassRepository::map, "SELECT " + COLUMNS + " FROM classes " + JOINS + " WHERE classes.id = $1", id);
    }

    public Optional<CourseClass> lockClass(SqlSession session, UUID id) {
        return session.findOne(
                ClassRepository::map,
                "SELECT " + COLUMNS + " FROM classes " + JOINS + " WHERE classes.id = $1 FOR UPDATE OF classes",
                id);
    }

    public UUID insert(SqlSession session, CourseClass.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO classes (
                    period_id, course_id, name, capacity, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $5, $6)
                RETURNING id""",
                input.periodId(), input.courseId(), input.name(), input.capacity(), createdBy, now);
    }

    public void update(SqlSession session, UUID id, CourseClass.Input input, UUID updatedBy, Instant now) {
        session.execute(
                "UPDATE classes SET name = $1, capacity = $2, updated_by = $3, updated_at = $4 WHERE id = $5",
                input.name(), input.capacity(), updatedBy, now, id);
    }

    /** Its lecturers and meetings go with it (ON DELETE CASCADE). */
    public void delete(SqlSession session, UUID id) {
        session.execute("DELETE FROM classes WHERE id = $1", id);
    }

    /**
     * CLS-02, CLS-03: writes who teaches when and where. PostgreSQL refuses a room or a lecturer that is taken, also by
     * another request at the same moment.
     */
    public void replaceTimetable(SqlSession session, UUID classId, CourseClass.Input input) {
        session.execute("DELETE FROM class_meetings WHERE class_id = $1", classId);
        session.execute("DELETE FROM class_lecturers WHERE class_id = $1", classId);
        int position = 1;
        for (UUID lecturerId : input.lecturerIds()) {
            session.execute(
                    "INSERT INTO class_lecturers (class_id, lecturer_id, position) VALUES ($1, $2, $3)",
                    classId, lecturerId, position++);
        }
        for (CourseClass.MeetingInput meeting : input.meetings()) {
            session.execute(
                    """
                    INSERT INTO class_meetings (class_id, period_id, room_id, weekday, starts_at, ends_at)
                    VALUES ($1, $2, $3, $4, $5, $6)""",
                    classId, input.periodId(), meeting.roomId(), meeting.weekday(), meeting.startsAt(), meeting.endsAt());
        }
        session.execute(
                """
                INSERT INTO lecturer_schedules (meeting_id, lecturer_id, period_id, weekday, during)
                SELECT class_meetings.id, class_lecturers.lecturer_id, class_meetings.period_id, class_meetings.weekday
                    , class_meetings.during
                FROM class_meetings
                JOIN class_lecturers ON class_lecturers.class_id = class_meetings.class_id
                WHERE class_meetings.class_id = $1""",
                classId);
    }

    public boolean hasSessions(SqlSession session, UUID classId) {
        return session.findOne(
                row -> true, "SELECT id FROM class_sessions WHERE class_id = $1 LIMIT 1", classId).isPresent();
    }

    // sessions

    public List<ClassSession> findSessions(SqlSession session, UUID classId) {
        return session.findAll(
                ClassRepository::mapSession,
                "SELECT " + SESSION_COLUMNS + " FROM class_sessions " + SESSION_JOINS
                        + " WHERE class_sessions.class_id = $1 ORDER BY class_sessions.number",
                classId);
    }

    public Optional<ClassSession> findSession(SqlSession session, UUID id) {
        return session.findOne(
                ClassRepository::mapSession,
                "SELECT " + SESSION_COLUMNS + " FROM class_sessions " + SESSION_JOINS + " WHERE class_sessions.id = $1",
                id);
    }

    public UUID insertSession(
            SqlSession session, UUID classId, UUID lecturerId, ClassSession.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO class_sessions (
                    class_id, number, held_on, lecturer_id, topic, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $6, $7)
                RETURNING id""",
                classId, input.number(), input.heldOn(), lecturerId, input.topic(), createdBy, now);
    }

    public void deleteSession(SqlSession session, UUID id) {
        session.execute("DELETE FROM student_attendances WHERE session_id = $1", id);
        session.execute("DELETE FROM class_sessions WHERE id = $1", id);
    }

    public boolean isOnLeave(SqlSession session, UUID employeeId, LocalDate date) {
        return session.findOne(
                row -> true,
                """
                SELECT id FROM leaves
                WHERE employee_id = $1 AND status = 'approved' AND $2 BETWEEN starts_on AND ends_on
                LIMIT 1""",
                employeeId, date).isPresent();
    }

    /** Every student of the class; {@code status} is null for one who wasn't marked. */
    public List<ClassSession.PresenceRow> findPresences(SqlSession session, ClassSession classSession) {
        return session.findAll(
                row -> new ClassSession.PresenceRow(
                        row.uuid("enrollment_id"),
                        row.text("student_number"),
                        row.text("full_name"),
                        row.choice("status", ClassSession.Presence.class)),
                """
                SELECT enrollments.id AS enrollment_id, students.student_number, students.full_name
                    , student_attendances.status
                FROM enrollments
                JOIN study_plans ON study_plans.id = enrollments.study_plan_id
                JOIN students ON students.id = study_plans.student_id
                LEFT JOIN student_attendances
                    ON student_attendances.enrollment_id = enrollments.id AND student_attendances.session_id = $1
                WHERE enrollments.class_id = $2 AND study_plans.status = 'approved'
                ORDER BY students.student_number""",
                classSession.id(), classSession.classId());
    }

    /** One statement for the whole class. */
    public void savePresences(SqlSession session, UUID sessionId, List<ClassSession.PresenceInput> presences) {
        session.execute(
                """
                INSERT INTO student_attendances (session_id, enrollment_id, status)
                SELECT $1, input.enrollment_id, input.status
                FROM unnest($2::uuid[], $3::text[]) AS input (enrollment_id, status)
                ON CONFLICT (session_id, enrollment_id) DO UPDATE SET status = excluded.status""",
                sessionId,
                presences.stream().map(ClassSession.PresenceInput::enrollmentId).toArray(UUID[]::new),
                presences.stream().map(presence -> presence.status().value()).toArray(String[]::new));
    }

    private static CourseClass map(ResultRow row) {
        return new CourseClass(
                row.uuid("id"),
                row.uuid("period_id"),
                row.text("period_code"),
                row.uuid("course_id"),
                row.text("course_code"),
                row.text("course_name"),
                row.integer("credits"),
                row.text("name"),
                row.integer("capacity"),
                row.integer("enrolled_count"),
                List.of(Json.fromText(row.text("lecturers"), CourseClass.Teacher[].class)),
                List.of(Json.fromText(row.text("meetings"), CourseClass.Meeting[].class)),
                row.time("graded_at"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static ClassSession mapSession(ResultRow row) {
        return new ClassSession(
                row.uuid("id"),
                row.uuid("class_id"),
                row.integer("number"),
                row.date("held_on"),
                row.uuid("lecturer_id"),
                row.text("lecturer_name"),
                row.text("topic"),
                row.integer("present_count"),
                row.time("created_at"),
                row.time("updated_at"));
    }
}
