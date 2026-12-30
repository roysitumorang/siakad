package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Student;
import com.roysitumorang.siakad.models.StudentSemester;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables students, student_number_counters and student_semesters. */
public final class StudentRepository {
    private static final String COLUMNS = """
            students.id, students.student_number, students.full_name, students.national_id_number
            , students.birth_place, students.birth_date, students.gender, students.mother_name, students.email
            , students.phone, students.address, students.study_program_id, study_programs.name AS study_program_name
            , students.curriculum_id, students.entry_period_id, academic_periods.code AS entry_period_code
            , students.entry_path, students.advisor_id, employees.full_name AS advisor_name, students.tuition_group
            , students.status, students.left_on, students.leaving_reason, students.created_at, students.updated_at""";
    private static final String JOINS = """
            JOIN study_programs ON study_programs.id = students.study_program_id
            JOIN academic_periods ON academic_periods.id = students.entry_period_id
            LEFT JOIN employees ON employees.id = students.advisor_id""";
    private static final PageQuery PAGE =
            new PageQuery("students", COLUMNS, JOINS, "students.student_number, students.id");
    private static final String SEMESTER_COLUMNS = """
            student_semesters.id, student_semesters.student_id, student_semesters.period_id, academic_periods.code
            , academic_periods.term, student_semesters.semester_number, student_semesters.status
            , student_semesters.reason, student_semesters.credits, student_semesters.gpa
            , student_semesters.total_credits, student_semesters.cumulative_gpa""";
    private static final String SEMESTER_FROM = """
             FROM student_semesters
            JOIN academic_periods ON academic_periods.id = student_semesters.period_id
            """;
    /**
     * STU-03: the number of a semester ($1 is the semester): the regular semesters since the student entered, without
     * those on leave.
     */
    private static final String SEMESTER_NUMBER = """
            (
                SELECT count(*)::integer
                FROM academic_periods AS past
                WHERE past.term <> 'short'
                    AND past.starts_on >= (SELECT starts_on FROM academic_periods WHERE id = students.entry_period_id)
                    AND past.starts_on <= (SELECT starts_on FROM academic_periods WHERE id = $1)
                    AND NOT EXISTS (
                        SELECT 1
                        FROM student_semesters
                        WHERE student_id = students.id AND period_id = past.id AND status = 'on_leave'
                    )
            )""";

    public Page<Student> findStudents(SqlSession session, Student.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .addIfPresent("students.study_program_id = ?", filter.studyProgramId())
                .addIfPresent("students.status = ?", filter.status())
                .addIfPresent("students.advisor_id = ?", filter.advisorId())
                .addKeyword("students.full_name", filter.keyword());
        return PAGE.find(session, conditions, page, StudentRepository::map);
    }

    public Optional<Student> findStudent(SqlSession session, UUID id) {
        return session.findOne(
                StudentRepository::map, "SELECT " + COLUMNS + " FROM students " + JOINS + " WHERE students.id = $1", id);
    }

    /** One change of a student's status, study plan or graduation at a time. */
    public Optional<Student> lockStudent(SqlSession session, UUID id) {
        return session.findOne(
                StudentRepository::map,
                "SELECT " + COLUMNS + " FROM students " + JOINS + " WHERE students.id = $1 FOR UPDATE OF students",
                id);
    }

    /** STU-01: two students admitted at once get different numbers, because the second waits for this row. */
    public int takeNextNumber(SqlSession session, UUID studyProgramId, int year) {
        return session.findExactlyOne(
                row -> row.integer("last_number"),
                """
                INSERT INTO student_number_counters AS counters (study_program_id, year, last_number) VALUES ($1, $2, 1)
                ON CONFLICT (study_program_id, year) DO UPDATE SET last_number = counters.last_number + 1
                RETURNING last_number""",
                studyProgramId, year);
    }

    public UUID insert(SqlSession session, String studentNumber, Student.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO students (
                    student_number, full_name, national_id_number, birth_place, birth_date, gender, mother_name
                    , email, phone, address, study_program_id, curriculum_id, entry_period_id, entry_path, advisor_id
                    , tuition_group, status, created_by, created_at, updated_by, updated_at
                ) VALUES (
                    $1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16, 'active', $17, $18, $17, $18
                )
                RETURNING id""",
                studentNumber, input.fullName(), input.nationalIdNumber(), input.birthPlace(), input.birthDate(),
                input.gender(), input.motherName(), input.contact().email(), input.contact().phone(),
                input.contact().address(), input.studyProgramId(), input.curriculumId(), input.entryPeriodId(),
                input.entryPath(), input.advisorId(), input.tuitionGroup(), createdBy, now);
    }

    /** The program and the semester of entry stay: the student number is made of them. */
    public void update(SqlSession session, UUID id, Student.Input input, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE students SET
                    full_name = $1, national_id_number = $2, birth_place = $3, birth_date = $4, gender = $5
                    , mother_name = $6, email = $7, phone = $8, address = $9, curriculum_id = $10, entry_path = $11
                    , advisor_id = $12, tuition_group = $13, updated_by = $14, updated_at = $15
                WHERE id = $16""",
                input.fullName(), input.nationalIdNumber(), input.birthPlace(), input.birthDate(), input.gender(),
                input.motherName(), input.contact().email(), input.contact().phone(), input.contact().address(),
                input.curriculumId(), input.entryPath(), input.advisorId(), input.tuitionGroup(), updatedBy, now, id);
    }

    public void updateContact(SqlSession session, UUID id, Student.Contact contact, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE students SET email = $1, phone = $2, address = $3, updated_by = $4, updated_at = $5
                WHERE id = $6""",
                contact.email(), contact.phone(), contact.address(), updatedBy, now, id);
    }

    public void leave(SqlSession session, UUID id, Student.Leaving leaving, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE students SET status = $1, left_on = $2, leaving_reason = $3, updated_by = $4, updated_at = $5
                WHERE id = $6""",
                leaving.status(), leaving.leftOn(), leaving.reason(), updatedBy, now, id);
    }

    // semesters

    /** The first semester first. */
    public List<StudentSemester> findSemesters(SqlSession session, UUID studentId) {
        return session.findAll(
                StudentRepository::mapSemester,
                "SELECT " + SEMESTER_COLUMNS + SEMESTER_FROM
                        + "WHERE student_semesters.student_id = $1 ORDER BY academic_periods.starts_on",
                studentId);
    }

    public Optional<StudentSemester> findSemester(SqlSession session, UUID studentId, UUID periodId) {
        return session.findOne(
                StudentRepository::mapSemester,
                "SELECT " + SEMESTER_COLUMNS + SEMESTER_FROM
                        + "WHERE student_semesters.student_id = $1 AND student_semesters.period_id = $2",
                studentId, periodId);
    }

    /** The average of the last regular semester with grades before {@code periodId} (IPS). */
    public Optional<BigDecimal> findLastGpa(SqlSession session, UUID studentId, UUID periodId) {
        return session.findOne(
                row -> row.decimal("gpa"),
                """
                SELECT student_semesters.gpa
                FROM student_semesters
                JOIN academic_periods ON academic_periods.id = student_semesters.period_id
                WHERE student_semesters.student_id = $1
                    AND student_semesters.gpa IS NOT NULL
                    AND academic_periods.term <> 'short'
                    AND academic_periods.starts_on < (SELECT starts_on FROM academic_periods WHERE id = $2)
                ORDER BY academic_periods.starts_on DESC
                LIMIT 1""",
                studentId, periodId);
    }

    /** Writes the student's status in a semester. Returns false when there is one already. */
    public boolean insertSemester(
            SqlSession session,
            UUID studentId,
            UUID periodId,
            StudentSemester.Status status,
            String reason,
            UUID createdBy,
            Instant now) {
        return session.execute(
                INSERT_SEMESTERS + """
                 WHERE students.id = $6
                ON CONFLICT ON CONSTRAINT student_semesters_period_key DO NOTHING""",
                periodId, status, reason, createdBy, now, studentId) == 1;
    }

    /** ACD-06: everyone who studies, had entered by then and has no status in the semester. */
    public void insertInactiveSemesters(SqlSession session, AcademicPeriod period, UUID createdBy, Instant now) {
        session.execute(
                INSERT_SEMESTERS + """
                 WHERE students.status = 'active'
                    AND (SELECT starts_on FROM academic_periods WHERE id = students.entry_period_id) <= $6
                ON CONFLICT ON CONSTRAINT student_semesters_period_key DO NOTHING""",
                period.id(), StudentSemester.Status.INACTIVE, "didn't register", createdBy, now, period.startsOn());
    }

    /** What was reached before comes along, so that the latest semester always has the student's average. */
    private static final String INSERT_SEMESTERS = """
            INSERT INTO student_semesters (
                student_id, period_id, semester_number, status, reason, total_credits, cumulative_gpa
                , created_by, created_at, updated_by, updated_at
            )
            SELECT students.id, $1, """ + SEMESTER_NUMBER + """
            , $2, $3, coalesce(last.total_credits, 0), last.cumulative_gpa, $4, $5::bigint, $4, $5::bigint
            FROM students
            LEFT JOIN LATERAL (
                SELECT student_semesters.total_credits, student_semesters.cumulative_gpa
                FROM student_semesters
                JOIN academic_periods ON academic_periods.id = student_semesters.period_id
                WHERE student_semesters.student_id = students.id
                    AND academic_periods.starts_on < (SELECT starts_on FROM academic_periods WHERE id = $1)
                ORDER BY academic_periods.starts_on DESC
                LIMIT 1
            ) AS last ON true""";

    /** Locks the semesters of these students, in one order, so that two calculations take turns. */
    public List<StudentSemester> lockSemesters(SqlSession session, List<UUID> studentIds) {
        return session.findAll(
                StudentRepository::mapSemester,
                "SELECT " + SEMESTER_COLUMNS + SEMESTER_FROM + """
                WHERE student_semesters.student_id = ANY($1)
                ORDER BY student_semesters.student_id, academic_periods.starts_on
                FOR UPDATE OF student_semesters""",
                (Object) studentIds.toArray(UUID[]::new));
    }

    public void updateResults(
            SqlSession session,
            UUID semesterId,
            int credits,
            BigDecimal gpa,
            int totalCredits,
            BigDecimal cumulativeGpa,
            Instant now) {
        session.execute(
                """
                UPDATE student_semesters SET
                    credits = $1, gpa = $2, total_credits = $3, cumulative_gpa = $4, updated_at = $5
                WHERE id = $6""",
                credits, gpa, totalCredits, cumulativeGpa, now, semesterId);
    }

    private static Student map(ResultRow row) {
        return new Student(
                row.uuid("id"),
                row.text("student_number"),
                row.text("full_name"),
                row.text("national_id_number"),
                row.text("birth_place"),
                row.date("birth_date"),
                row.choice("gender", Student.Gender.class),
                row.text("mother_name"),
                row.text("email"),
                row.text("phone"),
                row.text("address"),
                row.uuid("study_program_id"),
                row.text("study_program_name"),
                row.uuid("curriculum_id"),
                row.uuid("entry_period_id"),
                row.text("entry_period_code"),
                row.choice("entry_path", Student.EntryPath.class),
                row.uuid("advisor_id"),
                row.text("advisor_name"),
                row.integer("tuition_group"),
                row.choice("status", Student.Status.class),
                row.date("left_on"),
                row.text("leaving_reason"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static StudentSemester mapSemester(ResultRow row) {
        return new StudentSemester(
                row.uuid("id"),
                row.uuid("student_id"),
                row.uuid("period_id"),
                row.text("code"),
                row.choice("term", AcademicPeriod.Term.class),
                row.integer("semester_number"),
                row.choice("status", StudentSemester.Status.class),
                row.text("reason"),
                row.integer("credits"),
                row.decimal("gpa"),
                row.integer("total_credits"),
                row.decimal("cumulative_gpa"));
    }
}
