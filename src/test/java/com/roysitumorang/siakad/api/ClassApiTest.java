package com.roysitumorang.siakad.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.roysitumorang.siakad.models.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** docs/specs/09-classes.md, through the API. */
class ClassApiTest extends CampusApiTest {
    @Test
    @DisplayName("CLS-01, CLS-02, CLS-03: a room that is large enough, and nobody and nothing in two places")
    void timetable() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        String room = createRoom(30);
        String other = createLecturer(campus.program());
        Object monday = meeting(room, 1, "08:00", "10:30");
        post(admin, "/v1/classes", courseClass(campus.odd(), course, campus.lecturer(), 31, monday))
                .expect(422, "has only 30 seats");
        Answer created = post(admin, "/v1/classes", courseClass(campus.odd(), course, campus.lecturer(), 30, monday))
                .expect(201);
        assertEquals("08:00:00", created.get("meetings").get(0).get("starts_at").asText());
        String second = createCourse(campus.program(), 3);
        post(admin, "/v1/classes", courseClass(campus.odd(), second, other, 30, meeting(room, 1, "10:00", "11:00")))
                .expect(422, "the room has another class");
        post(admin, "/v1/classes", courseClass(campus.odd(), second, campus.lecturer(), 30, meeting(null, 1, "10:00", "11:00")))
                .expect(422, "a lecturer has another class");
        post(admin, "/v1/classes", courseClass(campus.odd(), second, campus.lecturer(), 30, meeting(room, 1, "10:30", "11:30")))
                .expect(201);
        post(admin, "/v1/classes", courseClass(campus.even(), course, campus.lecturer(), 30, monday)).expect(201);
        post(admin, "/v1/classes", courseClass(campus.odd(), course, other, 30, meeting(null, 5, "08:00", "09:00")))
                .expect(422, "already has a class with this name");
        delete(admin, "/v1/rooms/" + room).expect(422, "still meets in the room");
        assertEquals(2, get(campus.lecturerToken(),
                "/v1/classes?period_id=" + campus.odd() + "&lecturer_id=" + campus.lecturer()).get("total").asInt());
    }

    @Test
    @DisplayName("CLS-04: a lecturer stays until the semester ends")
    void lecturerStays() {
        Campus campus = createCampus();
        Map<String, Object> employee = employee(createPosition("lecturer"));
        String id = post(admin, "/v1/employees", employee).expect(201).id();
        put(admin, "/v1/employees/" + id + "/lecturer", lecturer(campus.program())).expect(200);
        put(admin, "/v1/employees/" + id, with(employee, "left_on", campus.oddDay().plusDays(30).toString())).expect(200);
        post(admin, "/v1/classes", courseClass(campus.odd(), createCourse(campus.program(), 3), id, 10,
                meeting(null, 1, "08:00", "09:00"))).expect(422, "leaves before the semester ends");
        post(admin, "/v1/classes", courseClass(campus.odd(), createCourse(campus.program(), 3), createEmployee("staff"), 10,
                meeting(null, 1, "08:00", "09:00"))).expect(404, "lecturer not found");
    }

    @Test
    @DisplayName("CLS-05, CLS-06: what students chose stays, and published grades fix the class")
    void changes() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        register(student, campus.odd());
        Map<String, Object> data =
                courseClass(campus.odd(), course, campus.lecturer(), 10, meeting(null, 2, "08:00", "09:40"));
        String id = post(admin, "/v1/classes", data).expect(201).id();
        Map<String, Object> moved = with(data, "meetings", List.of(meeting(null, 3, "08:00", "09:40")));
        put(admin, "/v1/classes/" + id, moved).expect(200);
        takeClasses(campus, student, campus.odd(), id);
        put(admin, "/v1/classes/" + id, data).expect(422, "the timetable can't change");
        assertEquals(20, put(admin, "/v1/classes/" + id, with(moved, "capacity", 20)).expect(200).get("capacity").asInt());
        delete(admin, "/v1/classes/" + id).expect(422, "has students");
        grade(campus, id, 80);
        put(admin, "/v1/classes/" + id, moved).expect(422, "already published");
        post(campus.lecturerToken(), "/v1/classes/" + id + "/sessions", body(
                "number", 1, "held_on", campus.oddDay().toString(), "topic", "x")).expect(422, "already published");
        String empty = createClass(campus.odd(), createCourse(campus.program(), 3), campus.lecturer(), 5, 5, 8);
        delete(admin, "/v1/classes/" + empty).expect(204);
    }

    @Test
    @DisplayName("SES-01, SES-02, SES-03: sessions of the own class, on days that were, with its own students")
    void sessions() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        register(student, campus.odd());
        String classId = createClass(campus.odd(), course, campus.lecturer(), 10, 2, 8);
        String plan = takeClasses(campus, student, campus.odd(), classId);
        String enrollment = get(student.token(), "/v1/study_plans/" + plan)
                .get("enrollments").get(0).get("id").asText();
        String path = "/v1/classes/" + classId + "/sessions";
        Map<String, Object> session = body("number", 1, "held_on", campus.oddDay().toString(), "topic", "Introduction",
                "attendances", List.of(body("enrollment_id", enrollment, "status", "present")));
        post(signInAs(Role.LECTURER, createLecturer(campus.program())), path, session).expect(404, "class not found");
        post(campus.lecturerToken(), path, with(session, "held_on", campus.oddDay().plusDays(1).toString()))
                .expect(422, "not in the future");
        post(campus.lecturerToken(), path, with(session, "held_on", campus.year() + "-07-31")).expect(422, "a day of the semester");
        Answer created = post(campus.lecturerToken(), path, session).expect(201);
        assertEquals(1, created.get("present_count").asInt());
        post(campus.lecturerToken(), path, session).expect(422, "a session with this number");
        post(admin, path, with(session, "number", 2)).expect(400, "lecturer_id: is required");
        String presences = "/v1/class_sessions/" + created.id() + "/attendances";
        assertEquals("sick", put(campus.lecturerToken(), presences, body(
                "attendances", List.of(body("enrollment_id", enrollment, "status", "sick"))))
                .expect(200).data().get(0).get("status").asText());
        put(campus.lecturerToken(), presences, body("attendances", List.of(body(
                "enrollment_id", campus.program(), "status", "present")))).expect(422, "isn't in the class");
        assertEquals(1, get(campus.lecturerToken(), presences).expect(200).data().size());

        String day = campus.oddDay().minusDays(1).toString();
        String leave = post(admin, "/v1/employees/" + campus.lecturer() + "/leaves", body(
                "leave_type", "sick", "starts_on", day, "ends_on", day, "reason", "flu")).expect(201).id();
        post(admin, "/v1/leaves/" + leave + "/approve", null).expect(200);
        post(campus.lecturerToken(), path, body("number", 2, "held_on", day, "topic", "x")).expect(422, "was on leave");
        assertEquals(1, get(campus.lecturerToken(), path).expect(200).data().size());
        delete(admin, "/v1/class_sessions/" + created.id()).expect(204);
        assertEquals(0, get(campus.lecturerToken(), path).expect(200).data().size());
    }

    @Test
    @DisplayName("PAY-03: a lecturer is paid for each session of the month")
    void sessionsArePaid() {
        Campus campus = createCampus();
        String classId = createClass(campus.odd(), createCourse(campus.program(), 3), campus.lecturer(), 10, 2, 8);
        String employee = "/v1/employees/" + campus.lecturer();
        post(admin, employee + "/contracts", body("contract_type", "permanent", "starts_on", "2027-01-01",
                "base_salary", 8_000_000)).expect(201);
        post(admin, employee + "/salary_components", body(
                "name", "Teaching", "kind", "allowance", "calculation", "per_session", "amount", 150_000)).expect(201);
        for (int number = 1; number <= 2; number++) {
            post(campus.lecturerToken(), "/v1/classes/" + classId + "/sessions", body(
                    "number", number, "held_on", campus.oddDay().toString(), "topic", "x")).expect(201);
        }
        String payroll = post(admin, "/v1/payrolls", body("year", campus.year(), "month", 8)).expect(201).id();
        post(admin, "/v1/payrolls/" + payroll + "/approve", null).expect(200);
        JsonNode payslip = get(campus.lecturerToken(), "/v1/payslips/mine").expect(200).data().get(0);
        assertEquals(2, payslip.get("session_count").asInt());
        assertEquals(8_300_000, payslip.get("net_pay").asLong());
    }
}
