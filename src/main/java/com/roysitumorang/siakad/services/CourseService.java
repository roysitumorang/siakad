package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.Course;
import com.roysitumorang.siakad.models.Curriculum;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.repositories.CourseRepository;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.SqlSession;
import java.util.List;
import java.util.UUID;

/** Courses with their prerequisites, and curricula. Rules: docs/specs/03-academic-structure.md. */
public final class CourseService {
    private final Database database;
    private final CourseRepository courseRepository;
    private final AcademicService academicService;
    private final CampusClock clock;

    public CourseService(
            Database database, CourseRepository courseRepository, AcademicService academicService, CampusClock clock) {
        this.database = database;
        this.courseRepository = courseRepository;
        this.academicService = academicService;
        this.clock = clock;
    }

    public Page<Course> findCourses(Course.Filter filter, PageRequest page) {
        return courseRepository.findCourses(database, filter, page);
    }

    public Course findCourse(UUID id) {
        return courseRepository.findCourse(database, id).orElseThrow(() -> ApplicationException.notFound("course"));
    }

    public Course create(Course.Input input, UUID createdBy) {
        requireProgram(input.studyProgramId());
        UUID id = database.inTransaction(transaction -> {
            UUID courseId = courseRepository.insert(transaction, input, createdBy, clock.now());
            savePrerequisites(transaction, courseId, input.prerequisiteIds());
            return courseId;
        });
        return findCourse(id);
    }

    public Course update(UUID id, Course.Input input, UUID updatedBy) {
        Course course = findCourse(id);
        requireProgram(input.studyProgramId());
        // ACD-02: every average of the past was calculated with the credits
        boolean isSameCredits = course.theoryCredits() == input.theoryCredits()
                && course.practiceCredits() == input.practiceCredits();
        if (!isSameCredits && courseRepository.hasClasses(database, id)) {
            throw ApplicationException.ruleBroken(
                    "the credits can't change once the course has classes; make a new course");
        }
        database.inTransaction(transaction -> {
            courseRepository.update(transaction, id, input, updatedBy, clock.now());
            savePrerequisites(transaction, id, input.prerequisiteIds());
            return null;
        });
        return findCourse(id);
    }

    /** ACD-03 */
    private void savePrerequisites(SqlSession transaction, UUID courseId, List<UUID> prerequisiteIds) {
        requireCourses(transaction, prerequisiteIds);
        courseRepository.lockPrerequisites(transaction);
        if (prerequisiteIds.contains(courseId)) {
            throw ApplicationException.ruleBroken("a course can't be its own prerequisite");
        }
        courseRepository.replacePrerequisites(transaction, courseId, prerequisiteIds);
        if (courseRepository.needsItself(transaction, courseId)) {
            throw ApplicationException.ruleBroken("one of the prerequisites needs this course itself");
        }
    }

    public void delete(UUID id, UUID deletedBy) {
        if (courseRepository.isNeeded(database, id)) {
            throw ApplicationException.ruleBroken("a curriculum or another course still needs the course");
        }
        courseRepository.delete(database, id, deletedBy, clock.now());
    }

    public Page<Curriculum> findCurricula(UUID studyProgramId, PageRequest page) {
        return courseRepository.findCurricula(database, studyProgramId, page);
    }

    public Curriculum findCurriculum(UUID id) {
        return courseRepository.findCurriculum(database, id)
                .orElseThrow(() -> ApplicationException.notFound("curriculum"));
    }

    public Curriculum createCurriculum(Curriculum.Input input, UUID createdBy) {
        requireProgram(input.studyProgramId());
        UUID id = database.inTransaction(transaction -> {
            requireCourses(transaction, input.courses().stream().map(Curriculum.ItemInput::courseId).toList());
            UUID curriculumId = courseRepository.insertCurriculum(transaction, input, createdBy, clock.now());
            courseRepository.replaceItems(transaction, curriculumId, input.courses());
            return curriculumId;
        });
        return findCurriculum(id);
    }

    public Curriculum updateCurriculum(UUID id, Curriculum.Input input, UUID updatedBy) {
        Curriculum curriculum = findCurriculum(id);
        // ACD-04
        if (!curriculum.studyProgramId().equals(input.studyProgramId())) {
            throw ApplicationException.ruleBroken("a curriculum stays with its study program");
        }
        database.inTransaction(transaction -> {
            requireCourses(transaction, input.courses().stream().map(Curriculum.ItemInput::courseId).toList());
            courseRepository.updateCurriculum(transaction, id, input, updatedBy, clock.now());
            courseRepository.replaceItems(transaction, id, input.courses());
            return null;
        });
        return findCurriculum(id);
    }

    public void deleteCurriculum(UUID id, UUID deletedBy) {
        if (courseRepository.hasStudents(database, id)) {
            throw ApplicationException.ruleBroken("the curriculum has students");
        }
        courseRepository.deleteCurriculum(database, id, deletedBy, clock.now());
    }

    private void requireProgram(UUID id) {
        if (id != null) {
            academicService.findProgram(id);
        }
    }

    private void requireCourses(SqlSession session, List<UUID> ids) {
        if (courseRepository.countExisting(session, ids) != ids.size()) {
            throw ApplicationException.notFound("one of the courses");
        }
    }
}
