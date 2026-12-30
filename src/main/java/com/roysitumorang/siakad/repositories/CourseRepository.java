package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Course;
import com.roysitumorang.siakad.models.Curriculum;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables courses, course_prerequisites, curricula and curriculum_courses. */
public final class CourseRepository {
    private static final String COLUMNS = """
            courses.id, courses.study_program_id, courses.code, courses.name, courses.theory_credits
            , courses.practice_credits, courses.credits, courses.created_at, courses.updated_at
            , ARRAY(
                SELECT prerequisite_id::text FROM course_prerequisites WHERE course_id = courses.id ORDER BY 1
            ) AS prerequisite_ids""";
    private static final PageQuery PAGE = new PageQuery("courses", COLUMNS, "", "courses.code, courses.id");
    private static final String CURRICULUM_COLUMNS = """
            curricula.id, curricula.study_program_id, curricula.name, curricula.start_year, curricula.created_at
            , curricula.updated_at""";
    private static final PageQuery CURRICULUM_PAGE =
            new PageQuery("curricula", CURRICULUM_COLUMNS, "", "curricula.start_year DESC, curricula.name, curricula.id");

    public Page<Course> findCourses(SqlSession session, Course.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .add("courses.deleted_at IS NULL")
                .addIfPresent("courses.study_program_id = ?", filter.studyProgramId())
                .addKeyword("courses.name", filter.keyword());
        return PAGE.find(session, conditions, page, CourseRepository::map);
    }

    public Optional<Course> findCourse(SqlSession session, UUID id) {
        return session.findOne(
                CourseRepository::map,
                "SELECT " + COLUMNS + " FROM courses WHERE id = $1 AND deleted_at IS NULL",
                id);
    }

    public int countExisting(SqlSession session, List<UUID> ids) {
        return session.findExactlyOne(
                row -> Math.toIntExact(row.number("total")),
                "SELECT count(*) AS total FROM courses WHERE id = ANY($1) AND deleted_at IS NULL",
                (Object) ids.toArray(UUID[]::new));
    }

    public UUID insert(SqlSession session, Course.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO courses (
                    study_program_id, code, name, theory_credits, practice_credits
                    , created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $6, $7)
                RETURNING id""",
                input.studyProgramId(), input.code(), input.name(), input.theoryCredits(), input.practiceCredits(),
                createdBy, now);
    }

    public void update(SqlSession session, UUID id, Course.Input input, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE courses SET
                    study_program_id = $1, code = $2, name = $3, theory_credits = $4, practice_credits = $5
                    , updated_by = $6, updated_at = $7
                WHERE id = $8""",
                input.studyProgramId(), input.code(), input.name(), input.theoryCredits(), input.practiceCredits(),
                updatedBy, now, id);
    }

    public void delete(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "courses", "course", id, deletedBy, now);
    }

    public boolean hasClasses(SqlSession session, UUID courseId) {
        return session.findOne(row -> true, "SELECT id FROM classes WHERE course_id = $1 LIMIT 1", courseId).isPresent();
    }

    /** True when a curriculum has the course, or another course asks for it. */
    public boolean isNeeded(SqlSession session, UUID courseId) {
        return session.findExactlyOne(
                row -> row.flag("needed"),
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM curriculum_courses
                    JOIN curricula ON curricula.id = curriculum_courses.curriculum_id
                    WHERE curriculum_courses.course_id = $1 AND curricula.deleted_at IS NULL
                ) OR EXISTS (
                    SELECT 1
                    FROM course_prerequisites
                    JOIN courses ON courses.id = course_prerequisites.course_id
                    WHERE course_prerequisites.prerequisite_id = $1 AND courses.deleted_at IS NULL
                ) AS needed""",
                courseId);
    }

    /** One change of prerequisites at a time, or two at once could close a circle together. */
    public void lockPrerequisites(SqlSession session) {
        session.execute("LOCK TABLE course_prerequisites IN SHARE ROW EXCLUSIVE MODE");
    }

    public void replacePrerequisites(SqlSession session, UUID courseId, List<UUID> prerequisiteIds) {
        session.execute("DELETE FROM course_prerequisites WHERE course_id = $1", courseId);
        for (UUID prerequisiteId : prerequisiteIds) {
            session.execute(
                    "INSERT INTO course_prerequisites (course_id, prerequisite_id) VALUES ($1, $2)",
                    courseId, prerequisiteId);
        }
    }

    /** ACD-03: true when the course needs itself, directly or through others. */
    public boolean needsItself(SqlSession session, UUID courseId) {
        return session.findExactlyOne(
                row -> row.flag("circular"),
                """
                WITH RECURSIVE needed (id) AS (
                    SELECT prerequisite_id FROM course_prerequisites WHERE course_id = $1
                    UNION
                    SELECT course_prerequisites.prerequisite_id
                    FROM needed
                    JOIN course_prerequisites ON course_prerequisites.course_id = needed.id
                )
                SELECT EXISTS (SELECT 1 FROM needed WHERE id = $1) AS circular""",
                courseId);
    }

    // curricula

    public Page<Curriculum> findCurricula(SqlSession session, UUID studyProgramId, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .add("curricula.deleted_at IS NULL")
                .addIfPresent("curricula.study_program_id = ?", studyProgramId);
        return CURRICULUM_PAGE.find(session, conditions, page, CourseRepository::mapCurriculum);
    }

    /** With its courses. */
    public Optional<Curriculum> findCurriculum(SqlSession session, UUID id) {
        return session.findOne(
                CourseRepository::mapCurriculum,
                "SELECT " + CURRICULUM_COLUMNS + " FROM curricula WHERE id = $1 AND deleted_at IS NULL",
                id).map(curriculum -> curriculum.withCourses(findItems(session, id)));
    }

    private static List<Curriculum.Item> findItems(SqlSession session, UUID curriculumId) {
        return session.findAll(
                row -> new Curriculum.Item(
                        row.uuid("course_id"),
                        row.text("code"),
                        row.text("name"),
                        row.integer("credits"),
                        row.integer("semester"),
                        row.flag("is_required")),
                """
                SELECT curriculum_courses.course_id, courses.code, courses.name, courses.credits
                    , curriculum_courses.semester, curriculum_courses.is_required
                FROM curriculum_courses
                JOIN courses ON courses.id = curriculum_courses.course_id
                WHERE curriculum_courses.curriculum_id = $1
                ORDER BY curriculum_courses.semester, courses.code""",
                curriculumId);
    }

    public UUID insertCurriculum(SqlSession session, Curriculum.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO curricula (study_program_id, name, start_year, created_by, created_at, updated_by, updated_at)
                VALUES ($1, $2, $3, $4, $5, $4, $5)
                RETURNING id""",
                input.studyProgramId(), input.name(), input.startYear(), createdBy, now);
    }

    public void updateCurriculum(SqlSession session, UUID id, Curriculum.Input input, UUID updatedBy, Instant now) {
        session.execute(
                "UPDATE curricula SET name = $1, start_year = $2, updated_by = $3, updated_at = $4 WHERE id = $5",
                input.name(), input.startYear(), updatedBy, now, id);
    }

    public void replaceItems(SqlSession session, UUID curriculumId, List<Curriculum.ItemInput> items) {
        session.execute("DELETE FROM curriculum_courses WHERE curriculum_id = $1", curriculumId);
        for (Curriculum.ItemInput item : items) {
            session.execute(
                    """
                    INSERT INTO curriculum_courses (curriculum_id, course_id, semester, is_required)
                    VALUES ($1, $2, $3, $4)""",
                    curriculumId, item.courseId(), item.semester(), item.isRequired());
        }
    }

    public void deleteCurriculum(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "curricula", "curriculum", id, deletedBy, now);
    }

    public boolean hasStudents(SqlSession session, UUID curriculumId) {
        return session.findOne(
                row -> true, "SELECT id FROM students WHERE curriculum_id = $1 LIMIT 1", curriculumId).isPresent();
    }

    private static Course map(ResultRow row) {
        return new Course(
                row.uuid("id"),
                row.uuid("study_program_id"),
                row.text("code"),
                row.text("name"),
                row.integer("theory_credits"),
                row.integer("practice_credits"),
                row.integer("credits"),
                row.texts("prerequisite_ids").stream().map(UUID::fromString).toList(),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static Curriculum mapCurriculum(ResultRow row) {
        return new Curriculum(
                row.uuid("id"),
                row.uuid("study_program_id"),
                row.text("name"),
                row.integer("start_year"),
                null,
                row.time("created_at"),
                row.time("updated_at"));
    }
}
