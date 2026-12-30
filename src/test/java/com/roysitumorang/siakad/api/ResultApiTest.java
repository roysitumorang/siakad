package com.roysitumorang.siakad.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.roysitumorang.siakad.models.Role;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/specs/11-grades.md to docs/specs/14-reports.md, through the API. */
class ResultApiTest extends CampusApiTest {
    private static JsonNode gradebookRow(Campus campus, String classId) {
        return get(campus.lecturerToken(), "/v1/classes/" + classId + "/gradebook").expect(200).get("rows").get(0);
    }

    private static void eventuallyHasGpa(Learner student, String periodId, double gpa) {
        eventually("the average is " + gpa, () -> semester(student, periodId).get("gpa").asDouble() == gpa);
    }

    @Test
    @DisplayName("GRD-01 to GRD-05, SES-04, RES-04: from the weights to a corrected grade")
    void grades() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        register(student, campus.odd());
        String classId = createClass(campus.odd(), course, campus.lecturer(), 10, 2, 8);
        String path = "/v1/classes/" + classId;
        Map<String, Object> assessments = body("assessments", List.of(
                body("name", "UTS", "kind", "midterm_exam", "weight", 40),
                body("name", "UAS", "kind", "final_exam", "weight", 60)));
        String lecturer = campus.lecturerToken();
        post(lecturer, path + "/publish_grades", null).expect(422, "has no students");
        takeClasses(campus, student, campus.odd(), classId);
        post(lecturer, path + "/publish_grades", null).expect(422, "has no assessments");
        JsonNode created = put(lecturer, path + "/assessments", assessments).expect(200).data();
        String enrollment = gradebookRow(campus, classId).get("enrollment_id").asText();
        put(lecturer, "/v1/assessments/" + created.get(0).get("id").asText() + "/scores", body("scores", List.of(
                body("enrollment_id", enrollment, "score", 80)))).expect(200);
        put(lecturer, path + "/assessments", assessments).expect(422, "once there are scores");
        post(lecturer, path + "/publish_grades", null).expect(422, "UAS has no scores yet");
        put(lecturer, "/v1/assessments/" + created.get(1).get("id").asText() + "/scores", body("scores", List.of(
                body("enrollment_id", enrollment, "score", 90.5)))).expect(200);
        assertEquals(86.30, gradebookRow(campus, classId).get("final_score").asDouble());

        // absent from the only session: the final exam doesn't count
        Map<String, Object> session = body("number", 1, "held_on", campus.oddDay().toString(), "topic", "x",
                "attendances", List.of(body("enrollment_id", enrollment, "status", "absent")));
        String sessionId = post(lecturer, path + "/sessions", session).expect(201).id();
        assertEquals(32.00, gradebookRow(campus, classId).get("final_score").asDouble());
        assertEquals(0, gradebookRow(campus, classId).get("attendance_percent").asInt());
        put(lecturer, "/v1/class_sessions/" + sessionId + "/attendances", body("attendances", List.of(
                body("enrollment_id", enrollment, "status", "excused")))).expect(200);

        String correction = "/v1/enrollments/" + enrollment + "/grade";
        put(admin, correction, body("score", 70, "reason", "x")).expect(422, "isn't published yet");
        assertEquals(0, get(student.token(), "/v1/students/me/transcript").expect(200).get("courses").size());
        travelTo(LocalDate.of(campus.year() + 1, 2, 11));
        post(lecturer, path + "/publish_grades", null).expect(422, "ask the academic office");
        post(admin, path + "/publish_grades", null).expect(200);
        post(admin, path + "/publish_grades", null).expect(422, "already published");
        eventuallyHasGpa(student, campus.odd(), 4.00);

        put(lecturer, correction, body("score", 70, "reason", "wrong sum")).expect(403);
        assertEquals("B", put(admin, correction, body("score", 70, "reason", "wrong sum")).expect(200)
                .get("letter").asText());
        eventuallyHasGpa(student, campus.odd(), 3.00);
        long corrections = DATABASE.findExactlyOne(
                row -> row.number("total"),
                "SELECT count(*) AS total FROM grade_corrections WHERE enrollment_id = $1 AND old_letter = 'A'",
                UUID.fromString(enrollment));
        assertEquals(1, corrections);
        JsonNode counts = get(admin, "/v1/reports/grades?period_id=" + campus.odd()).expect(200).data();
        assertEquals("B", counts.get(0).get("letter").asText());
    }

    @Test
    @DisplayName("KRS-03, RES-01 to RES-04, GRA-01 to GRA-04: two semesters, a repeated course and a diploma")
    void fromTheFirstClassToTheDiploma() {
        Campus campus = createCampus();
        String first = createCourse(campus.program(), 4);
        String second = createCourse(campus.program(), 2, first);
        Learner student = createStudent(campus, createCurriculum(campus.program(), first, second));
        createRate(campus, TUITION);
        register(student, campus.odd());
        String plan = createPlan(student, campus.odd());
        String needing = createClass(campus.odd(), second, campus.lecturer(), 10, 2, 8);
        choose(student, plan, needing).expect(422, "needs a pass in");
        String firstClass = createClass(campus.odd(), first, campus.lecturer(), 10, 1, 8);
        choose(student, plan, firstClass).expect(201);
        post(student.token(), "/v1/study_plans/" + plan + "/submit", null).expect(200);
        post(campus.lecturerToken(), "/v1/study_plans/" + plan + "/approve", null).expect(200);
        // a D is no pass
        grade(campus, firstClass, 45);
        eventuallyHasGpa(student, campus.odd(), 1.00);
        assertEquals(0, semester(student, campus.odd()).get("total_credits").asInt());
        String enrollment = get(student.token(), "/v1/study_plans/" + plan).get("enrollments").get(0).get("id").asText();
        put(admin, "/v1/enrollments/" + enrollment + "/grade", body("score", 58, "reason", "recount")).expect(200);
        eventuallyHasGpa(student, campus.odd(), 2.00);
        assertEquals(4, semester(student, campus.odd()).get("total_credits").asInt());

        travelTo(campus.evenDay());
        register(student, campus.even());
        String again = createClass(campus.even(), first, campus.lecturer(), 10, 1, 8);
        String next = createClass(campus.even(), second, campus.lecturer(), 10, 2, 8);
        String evenPlan = takeClasses(campus, student, campus.even(), again, next);
        assertEquals(18, get(student.token(), "/v1/study_plans/" + evenPlan).get("maximum_credits").asInt());
        JsonNode missing = get(student.token(), "/v1/graduations/eligibility").expect(200).get("missing");
        assertTrue(missing.toString().contains("4 of 6 credits are passed"));
        assertTrue(missing.toString().contains("a class isn't graded yet"));
        post(student.token(), "/v1/graduations", body("thesis_title", "Kafka")).expect(422, "can't graduate yet");
        grade(campus, again, 95);
        grade(campus, next, 77);
        // 4 × 4.00 and 2 × 3.30: the first attempt doesn't count any more, but stays in its semester
        eventuallyHasGpa(student, campus.even(), 3.77);
        eventually("the credits", () -> semester(student, campus.even()).get("total_credits").asInt() == 6);
        assertEquals(3.77, semester(student, campus.even()).get("cumulative_gpa").asDouble());
        assertEquals(2.00, semester(student, campus.odd()).get("cumulative_gpa").asDouble());
        JsonNode transcript = get(student.token(), "/v1/students/me/transcript").expect(200).data();
        assertEquals(2, transcript.get("courses").size());
        assertEquals(3.77, transcript.get("cumulative_gpa").asDouble());
        assertEquals(1, get(student.token(), "/v1/students/me/results?period_id=" + campus.odd()).expect(200)
                .get("courses").size());
        get(student.token(), "/v1/students/me/results").expect(400, "period_id: is required");

        String graduation = post(student.token(), "/v1/graduations", body("thesis_title", "Kafka")).expect(201).id();
        post(student.token(), "/v1/graduations", body("thesis_title", "Kafka")).expect(422, "already asked");
        post(admin, "/v1/graduations/" + graduation + "/reject", body("note", "the thesis isn't bound")).expect(200);
        graduation = post(student.token(), "/v1/graduations", body("thesis_title", "Kafka")).expect(201).id();
        Map<String, Object> approval = body("diploma_number", "DN" + next(), "graduated_on", campus.evenDay().toString());
        Answer approved = post(admin, "/v1/graduations/" + graduation + "/approve", approval).expect(200);
        assertEquals("cum_laude", approved.get("predicate").asText());
        assertEquals(3.77, approved.get("cumulative_gpa").asDouble());
        post(admin, "/v1/graduations/" + graduation + "/approve", approval).expect(422, "already approved");
        assertEquals("graduated", get(student.token(), "/v1/students/me").get("status").asText());
        assertEquals(2, get(student.token(), "/v1/graduations/mine").get("total").asInt());
    }

    @Test
    @DisplayName("GRA-02: no diploma with an unpaid invoice or without an accreditation")
    void nothingIsOpen() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 6);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        register(student, campus.odd());
        String classId = createClass(campus.odd(), course, campus.lecturer(), 10, 1, 8);
        takeClasses(campus, student, campus.odd(), classId);
        grade(campus, classId, 90);
        assertEquals(0, get(student.token(), "/v1/graduations/eligibility").get("missing").size());
        createInvoice(student, campus.even());
        assertTrue(get(student.token(), "/v1/graduations/eligibility").raw().contains("an invoice isn't paid"));
        travelTo(LocalDate.of(2100, 1, 1));
        assertTrue(get(student.token(), "/v1/graduations/eligibility").raw().contains("isn't accredited"));
    }

    @Test
    @DisplayName("KRS-02: a short term is free and small")
    void shortTerm() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 10);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        String year = String.valueOf(campus.year() + 1);
        String period = post(admin, "/v1/academic_periods", body("year", campus.year(), "term", "short",
                "starts_on", year + "-07-01", "ends_on", year + "-07-31", "plan_starts_on", year + "-07-01",
                "plan_ends_on", year + "-07-10", "grading_ends_on", year + "-08-05")).expect(201).id();
        travelTo(LocalDate.of(campus.year() + 1, 7, 2));
        String plan = createPlan(student, period);
        choose(student, plan, createClass(period, course, campus.lecturer(), 10, 1, 8)).expect(422, "and 9 are allowed");
        post(admin, "/v1/invoices/generate", body("period_id", period, "due_on", "2099-01-01")).expect(422, "regular semester");
    }

    @Test
    @DisplayName("RPT-01 to RPT-04: the reports")
    void reports() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        String curriculum = createCurriculum(campus.program(), course);
        createRate(campus, TUITION);
        Learner student = createStudent(campus, curriculum);
        createStudent(campus, curriculum);
        register(student, campus.odd());
        String assistant = createLecturer(campus.program());
        Map<String, Object> shared = courseClass(campus.odd(), course, campus.lecturer(), 10, meeting(null, 1, "08:00", "09:00"));
        post(admin, "/v1/classes", with(shared, "lecturer_ids", List.of(campus.lecturer(), assistant))).expect(201);

        JsonNode count = find(get(admin, "/v1/reports/students").expect(200).data(), "study_program_id", campus.program());
        assertEquals(2, count.get("active").asInt());
        JsonNode tuition = find(
                get(admin, "/v1/reports/tuition?period_id=" + campus.odd()).expect(200).data(),
                "study_program_id", campus.program());
        assertEquals(2 * TUITION, tuition.get("billed").asLong());
        assertEquals(TUITION, tuition.get("paid").asLong());
        assertEquals(TUITION, tuition.get("outstanding").asLong());
        JsonNode load = find(
                get(signInAs(Role.HR, null), "/v1/reports/teaching_loads?period_id=" + campus.odd()).expect(200).data(),
                "lecturer_id", assistant);
        assertEquals(1.50, load.get("credits").asDouble());
        assertEquals(0, get(admin, "/v1/reports/grades?period_id=" + campus.odd()).expect(200).data().size());
        get(signInAs(Role.HR, null), "/v1/reports/tuition?period_id=" + campus.odd()).expect(403);
    }

    private static JsonNode find(JsonNode rows, String name, String value) {
        for (JsonNode row : rows) {
            if (row.get(name).asText().equals(value)) {
                return row;
            }
        }
        throw new AssertionError("no row with " + name + " " + value);
    }
}
