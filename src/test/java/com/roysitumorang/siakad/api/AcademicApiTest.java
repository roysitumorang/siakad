package com.roysitumorang.siakad.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.roysitumorang.siakad.models.Role;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/specs/02-settings.md and docs/specs/03-academic-structure.md, through the API. */
class AcademicApiTest extends CampusApiTest {
    @Test
    @DisplayName("MST-01, MST-02, MST-03: everyone reads the rules, an admin changes them")
    void settings() {
        String academic = signInAs(Role.ACADEMIC, null);
        JsonNode setting = get(academic, "/v1/setting").expect(200).data();
        assertEquals(20, setting.get("first_year_credits").asInt());
        put(academic, "/v1/setting", setting).expect(403);
        assertTrue(put(admin, "/v1/setting", setting).expect(200).raw().contains("\"passing_grade_point\":2.00"));
        JsonNode scales = get(academic, "/v1/grade_scales").expect(200).data();
        assertEquals("A", scales.get(0).get("letter").asText());
        assertEquals(scales, put(admin, "/v1/grade_scales", body("grade_scales", scales)).expect(200).data());
        JsonNode limits = get(academic, "/v1/credit_limits").expect(200).data();
        assertEquals(limits, put(admin, "/v1/credit_limits", body("credit_limits", limits)).expect(200).data());
    }

    @Test
    @DisplayName("ACD-01: faculties and programs that are in use stay")
    void programs() {
        Map<String, Object> program = program();
        String id = post(admin, "/v1/study_programs", program).expect(201).id();
        post(admin, "/v1/study_programs", with(program(), "code", program.get("code"))).expect(422, "with this code");
        post(admin, "/v1/study_programs", with(program(), "accreditation", "none")).expect(400, "accreditation_expires_on");
        delete(admin, "/v1/faculties/" + program.get("faculty_id")).expect(422, "still has study programs");
        delete(admin, "/v1/study_programs/" + id).expect(204);
        delete(admin, "/v1/faculties/" + program.get("faculty_id")).expect(204);
        post(signInAs(Role.FINANCE, null), "/v1/faculties", body("code", "X", "name", "X")).expect(403);
    }

    @Test
    @DisplayName("ACD-02: the credits of a course stay once it was taught")
    void creditsStay() {
        Campus campus = createCampus();
        Map<String, Object> course = course(campus.program(), 3);
        String id = post(admin, "/v1/courses", course).expect(201).id();
        put(admin, "/v1/courses/" + id, with(course, "theory_credits", 2)).expect(200);
        createClass(campus.odd(), id, campus.lecturer(), 10, 1, 8);
        put(admin, "/v1/courses/" + id, course).expect(422, "the credits can't change");
        put(admin, "/v1/courses/" + id, with(course, "theory_credits", 2, "name", "Algorithms")).expect(200);
    }

    @Test
    @DisplayName("ACD-03: prerequisites never go in a circle")
    void prerequisitesHaveNoCircle() {
        String program = createProgram();
        Map<String, Object> first = course(program, 3);
        String firstId = post(admin, "/v1/courses", first).expect(201).id();
        String second = createCourse(program, 3, firstId);
        String third = createCourse(program, 3, second);
        put(admin, "/v1/courses/" + firstId, with(first, "prerequisite_ids", List.of(third)))
                .expect(422, "needs this course itself");
        put(admin, "/v1/courses/" + firstId, with(first, "prerequisite_ids", List.of(firstId)))
                .expect(422, "its own prerequisite");
        assertEquals(0, get(admin, "/v1/courses/" + firstId).get("prerequisite_ids").size());
        delete(admin, "/v1/courses/" + firstId).expect(422, "still needs the course");
        delete(admin, "/v1/courses/" + third).expect(204);
    }

    @Test
    @DisplayName("ACD-04: a curriculum belongs to one program, and stays while it has students")
    void curricula() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        String id = createCurriculum(campus.program(), course);
        assertEquals(1, get(admin, "/v1/curricula/" + id).expect(200).get("courses").size());
        put(admin, "/v1/curricula/" + id, body("study_program_id", createProgram(), "name", "X", "start_year", 2027,
                "courses", List.of(body("course_id", course, "semester", 1)))).expect(422, "stays with its study program");
        createStudent(campus, id);
        delete(admin, "/v1/curricula/" + id).expect(422, "has students");
        delete(admin, "/v1/study_programs/" + campus.program()).expect(422, "still has active students");
    }

    @Test
    @DisplayName("ACD-05: semesters follow each other")
    void periods() {
        Campus campus = createCampus();
        assertEquals(campus.year() + "1", get(admin, "/v1/academic_periods/current").expect(200).get("code").asText());
        post(admin, "/v1/academic_periods", period(campus.year(), "odd")).expect(422);
        post(admin, "/v1/academic_periods", with(period(campus.year(), "short"),
                "starts_on", campus.year() + 1 + "-06-30", "ends_on", campus.year() + 1 + "-07-20"))
                .expect(422, "another semester has some of these days");
        put(admin, "/v1/academic_periods/" + campus.odd(), period(campus.year(), "even")).expect(422, "can't change");
        assertEquals(campus.year() + "-08-30", put(admin, "/v1/academic_periods/" + campus.odd(),
                with(period(campus.year(), "odd"), "plan_ends_on", campus.year() + "-08-30"))
                .expect(200).get("plan_ends_on").asText());
    }

    @Test
    @DisplayName("ACD-06, FEE-06: closing a semester waits for the grades, and leaves who didn't register inactive")
    void closing() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        String curriculum = createCurriculum(campus.program(), course);
        createRate(campus, TUITION);
        Learner present = createStudent(campus, curriculum);
        Learner absent = createStudent(campus, curriculum);
        register(present, campus.odd());
        String classId = createClass(campus.odd(), course, campus.lecturer(), 10, 1, 8);
        takeClasses(campus, present, campus.odd(), classId);
        String close = "/v1/academic_periods/" + campus.odd() + "/close";
        post(admin, close, null).expect(422, "the semester runs until");
        travelTo(LocalDate.of(campus.year() + 1, 2, 5));
        post(admin, close, null).expect(422, "aren't graded yet");
        grade(campus, classId, 90);
        assertFalse(post(admin, close, null).expect(200).get("closed_at").isNull());
        assertEquals("inactive", semester(absent, campus.odd()).get("status").asText());
        assertEquals("active", semester(present, campus.odd()).get("status").asText());
        assertEquals("cancelled",
                get(absent.token(), "/v1/invoices/mine").expect(200).rows().get(0).get("status").asText());
        post(admin, close, null).expect(422, "the semester is closed");
        post(admin, "/v1/classes", courseClass(campus.odd(), course, campus.lecturer(), 5, meeting(null, 1, "08:00", "09:00")))
                .expect(422, "the semester is closed");
    }

    @Test
    @DisplayName("NTF-01: accreditations that end soon and grades that are late")
    void reminders() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        register(student, campus.odd());
        takeClasses(campus, student, campus.odd(), createClass(campus.odd(), course, campus.lecturer(), 10, 1, 8));
        Map<String, Object> ending = with(program(), "accreditation_expires_on", campus.oddDay().plusDays(10).toString());
        post(admin, "/v1/study_programs", ending).expect(201);
        TestServer.APPLICATION.remind();
        String academic = signInAs(Role.ACADEMIC, null);
        assertTrue(get(academic, "/v1/notifications?limit=100").raw()
                .contains("The accreditation of " + ending.get("name") + " expires on"));
        String late = "(" + campus.year() + "1) were due on";
        assertFalse(get(academic, "/v1/notifications?limit=100").raw().contains(late));
        travelTo(LocalDate.of(campus.year() + 1, 2, 11));
        TestServer.APPLICATION.remind();
        assertTrue(get(academic, "/v1/notifications?limit=100").raw().contains(late));
    }
}
