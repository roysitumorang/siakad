package com.roysitumorang.siakad.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.roysitumorang.siakad.models.Role;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/specs/04-students.md and docs/specs/08-tuition.md, through the API. */
class StudentApiTest extends CampusApiTest {
    @Test
    @DisplayName("STU-01, STU-02, STU-07: a new student gets a number and an account")
    void admission() {
        Campus campus = createCampus();
        String curriculum = createCurriculum(campus.program(), createCourse(campus.program(), 3));
        String code = get(admin, "/v1/study_programs/" + campus.program()).get("code").asText();
        Learner first = createStudent(campus, curriculum);
        assertEquals(campus.year() % 100 + code + "0001", first.number());
        assertEquals(campus.year() % 100 + code + "0002", createStudent(campus, curriculum).number());
        assertEquals("student", get(first.token(), "/v1/users/me").expect(200).get("role").asText());

        Map<String, Object> student = student(campus, curriculum);
        String id = post(admin, "/v1/students", student).expect(201).id();
        post(admin, "/v1/students", student).expect(422, "already studies in the program");
        post(admin, "/v1/students", with(student, "curriculum_id", createCurriculum(
                createProgram(), createCourse(null, 2)))).expect(422, "belongs to another study program");
        put(admin, "/v1/students/" + id, with(student, "entry_period_id", campus.even())).expect(422, "student number");
        assertEquals("Siti", put(admin, "/v1/students/" + id, with(student, "full_name", "Siti")).expect(200)
                .get("full_name").asText());
        put(first.token(), "/v1/students/me/contact", body("email", "nothing", "phone", "1")).expect(400, "e-mail");
        put(first.token(), "/v1/students/me/contact", body("email", "a@b.id", "phone", "1")).expect(200);
    }

    @Test
    @DisplayName("STU-01: students admitted at once get different numbers")
    void numbersAreUnique() throws Exception {
        Campus campus = createCampus();
        String curriculum = createCurriculum(campus.program(), createCourse(campus.program(), 3));
        List<Map<String, Object>> students = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            Map<String, Object> student = student(campus, curriculum);
            student.remove("password");
            students.add(student);
        }
        List<Future<Answer>> answers;
        try (ExecutorService offices = Executors.newVirtualThreadPerTaskExecutor()) {
            answers = students.stream().map(student -> offices.submit(() -> post(admin, "/v1/students", student))).toList();
        }
        List<String> numbers = new ArrayList<>();
        for (Future<Answer> answer : answers) {
            numbers.add(answer.get().expect(201).get("student_number").asText());
        }
        assertEquals(20, numbers.stream().distinct().count());
        assertTrue(numbers.stream().anyMatch(number -> number.endsWith("0020")));
    }

    @Test
    @DisplayName("STU-03, STU-04: a semester of leave costs nothing and isn't counted")
    void semesterLeave() {
        Campus campus = createCampus();
        Learner student = createStudent(campus, createCurriculum(campus.program(), createCourse(campus.program(), 3)));
        createRate(campus, TUITION);
        String invoice = createInvoice(student, campus.odd());
        String path = "/v1/students/" + student.id() + "/semester_leaves";
        post(admin, path, body("period_id", campus.odd(), "reason", "health")).expect(201);
        assertEquals("cancelled", get(admin, "/v1/invoices/" + invoice).get("status").asText());
        assertEquals("on_leave", semester(student, campus.odd()).get("status").asText());
        assertEquals(0, post(admin, "/v1/invoices/generate", body("period_id", campus.odd(), "due_on", "2099-01-01"))
                .expect(201).get("created").asInt());
        post(admin, path, body("period_id", campus.odd(), "reason", "again")).expect(422, "already has a status");
        register(student, campus.even());
        assertEquals(1, semester(student, campus.even()).get("semester_number").asInt());
        post(admin, path, body("period_id", campus.even(), "reason", "late")).expect(422, "already paid");
    }

    @Test
    @DisplayName("STU-05: lecturers see their advisees, students themselves")
    void privacy() {
        Campus campus = createCampus();
        String curriculum = createCurriculum(campus.program(), createCourse(campus.program(), 3));
        Learner student = createStudent(campus, curriculum);
        Answer seen = get(campus.lecturerToken(), "/v1/students/" + student.id()).expect(200);
        assertTrue(seen.get("national_id_number").isNull() && seen.get("mother_name").isNull());
        assertFalse(get(admin, "/v1/students/" + student.id()).expect(200).get("mother_name").isNull());
        assertFalse(get(signInAs(Role.FINANCE, null), "/v1/students?limit=100").raw().contains("Mother"));
        assertEquals(1, get(campus.lecturerToken(), "/v1/students").get("total").asInt());
        String other = signInAs(Role.LECTURER, createLecturer(campus.program()));
        get(other, "/v1/students/" + student.id()).expect(404, "student not found");
        get(other, "/v1/students/" + student.id() + "/transcript").expect(404);
        assertEquals(0, get(other, "/v1/students").get("total").asInt());
        get(student.token(), "/v1/students/" + student.id()).expect(403);
        assertEquals(student.number(), get(student.token(), "/v1/students/me").expect(200).get("student_number").asText());
        get(signInAs(Role.FINANCE, null), "/v1/students/" + student.id() + "/transcript").expect(403);
    }

    @Test
    @DisplayName("STU-06: who leaves, leaves for good")
    void leaving() {
        Campus campus = createCampus();
        Learner student = createStudent(campus, createCurriculum(campus.program(), createCourse(campus.program(), 3)));
        Map<String, Object> leaving = body("status", "resigned", "left_on", campus.oddDay().toString(), "reason", "work");
        post(admin, "/v1/students/" + student.id() + "/leave", leaving).expect(200);
        post(admin, "/v1/students/" + student.id() + "/leave", leaving).expect(422, "the student is resigned");
        assertEquals("resigned", get(student.token(), "/v1/students/me").expect(200).get("status").asText());
    }

    @Test
    @DisplayName("FEE-01, FEE-02: one invoice per student and semester, at the rate of the group")
    void invoices() {
        Campus campus = createCampus();
        Learner student = createStudent(campus, createCurriculum(campus.program(), createCourse(campus.program(), 3)));
        Map<String, Object> generation = body("period_id", campus.odd(), "due_on", "2099-01-01");
        assertTrue(post(admin, "/v1/invoices/generate", generation).expect(201).get("without_rate").asInt() >= 1);
        assertEquals(0, get(student.token(), "/v1/invoices/mine").get("total").asInt());
        createRate(campus, TUITION);
        post(admin, "/v1/tuition_rates", body("study_program_id", campus.program(), "entry_year", campus.year(),
                "tuition_group", 3, "amount", 1)).expect(422, "already exists");
        assertEquals(1, post(admin, "/v1/invoices/generate", generation).expect(201).get("created").asInt());
        assertEquals(0, post(admin, "/v1/invoices/generate", generation).expect(201).get("created").asInt());
        JsonNode invoice = get(student.token(), "/v1/invoices/mine").rows().get(0);
        assertEquals(TUITION, invoice.get("amount").asLong());
        String rate = get(admin, "/v1/tuition_rates?study_program_id=" + campus.program()).rows().get(0).get("id").asText();
        put(admin, "/v1/tuition_rates/" + rate, body("amount", 6_000_000)).expect(200);
        assertEquals(TUITION, get(admin, "/v1/invoices/" + invoice.get("id").asText()).get("amount").asLong());
    }

    @Test
    @DisplayName("FEE-03, FEE-04: in instalments, never too much, and the last one registers the student")
    void payments() {
        Campus campus = createCampus();
        Learner student = createStudent(campus, createCurriculum(campus.program(), createCourse(campus.program(), 3)));
        createRate(campus, TUITION);
        String finance = signInAs(Role.FINANCE, null);
        String path = "/v1/invoices/" + createInvoice(student, campus.odd()) + "/payments";
        String reference = "TRX" + next();
        Map<String, Object> half = body("method", "bank_transfer", "amount", TUITION / 2, "reference", reference);
        assertEquals("unpaid", post(finance, path, half).expect(201).get("status").asText());
        post(finance, path, half).expect(422, "already written down");
        post(finance, path, with(half, "reference", "X" + next(), "amount", TUITION)).expect(422, "only 2500000 is still owed");
        assertTrue(semester(student, campus.odd()) == null);
        assertEquals("paid", post(finance, path, with(half, "reference", "Y" + next())).expect(201).get("status").asText());
        post(finance, path, with(half, "reference", "Z" + next())).expect(422, "the invoice is paid");
        assertEquals(2, get(finance, path).expect(200).data().size());
        eventually("the student is active", () -> semester(student, campus.odd()) != null);
        assertEquals("active", semester(student, campus.odd()).get("status").asText());
        get(student.token(), path).expect(403);
    }

    @Test
    @DisplayName("FEE-05: a full scholarship pays the invoice")
    void discounts() {
        Campus campus = createCampus();
        Learner student = createStudent(campus, createCurriculum(campus.program(), createCourse(campus.program(), 3)));
        createRate(campus, TUITION);
        String path = "/v1/invoices/" + createInvoice(student, campus.odd()) + "/discount";
        put(admin, path, body("discount", TUITION + 1, "reason", "KIP-K")).expect(422, "more than is still owed");
        assertEquals("unpaid", put(admin, path, body("discount", 1, "reason", "KIP-K")).expect(200).get("status").asText());
        assertEquals("paid",
                put(admin, path, body("discount", TUITION, "reason", "KIP-K")).expect(200).get("status").asText());
        eventually("the student is active", () -> semester(student, campus.odd()) != null);
    }
}
