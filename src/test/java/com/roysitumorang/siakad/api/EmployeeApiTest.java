package com.roysitumorang.siakad.api;

import com.roysitumorang.siakad.models.Role;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/specs/05-employees.md, through the API. */
class EmployeeApiTest extends CampusApiTest {
    @Test
    @DisplayName("HR-01: an employee number and a national id number belong to one employee")
    void numbersAreUnique() {
        String position = createPosition("staff");
        Map<String, Object> employee = employee(position);
        post(admin, "/v1/employees", employee).expect(201);
        post(admin, "/v1/employees", with(employee(position), "employee_number", employee.get("employee_number")))
                .expect(422, "an employee with this number");
        post(admin, "/v1/employees", with(employee(position), "national_id_number", employee.get("national_id_number")))
                .expect(422, "national id number");
        post(admin, "/v1/employees", with(employee(position), "national_id_number", "123")).expect(400, "16 digits");
    }

    @Test
    @DisplayName("HR-02: a position in use keeps its job type")
    void positionKeepsItsJob() {
        String position = createPosition("lecturer");
        String employee = post(admin, "/v1/employees", employee(position)).expect(201).id();
        put(admin, "/v1/positions/" + position, body("name", "Senior lecturer " + next(), "job_type", "lecturer")).expect(200);
        put(admin, "/v1/positions/" + position, body("name", "Library", "job_type", "staff")).expect(422);
        delete(admin, "/v1/positions/" + position).expect(422, "still has employees");
        delete(admin, "/v1/employees/" + employee).expect(204);
        delete(admin, "/v1/positions/" + position).expect(204);
    }

    @Test
    @DisplayName("HR-03: one contract at a time")
    void contractsDontOverlap() {
        String path = "/v1/employees/" + createEmployee("staff") + "/contracts";
        post(admin, path, body("contract_type", "fixed_term", "starts_on", "2027-01-01", "ends_on", "2027-06-30",
                "base_salary", 5_000_000)).expect(201);
        Map<String, Object> permanent = body(
                "contract_type", "permanent", "starts_on", "2027-06-30", "base_salary", 6_000_000);
        post(admin, path, permanent).expect(422, "already has a contract in that period");
        String id = post(admin, path, with(permanent, "starts_on", "2027-07-01")).expect(201).id();
        assertTrue(get(admin, path).data().get(0).get("ends_on").isNull());
        put(admin, "/v1/contracts/" + id + "/end", body("ends_on", "2027-06-01")).expect(422);
        assertEquals("2027-12-31",
                put(admin, "/v1/contracts/" + id + "/end", body("ends_on", "2027-12-31")).expect(200)
                        .get("ends_on").asText());
    }

    @Test
    @DisplayName("HR-04: the last working day ends the contract, and waits for planned leaves")
    void leavingTheUniversity() {
        Map<String, Object> body = employee(createPosition("staff"));
        String id = post(admin, "/v1/employees", body).expect(201).id();
        post(admin, "/v1/employees/" + id + "/contracts", body(
                "contract_type", "permanent", "starts_on", "2026-01-01", "base_salary", 5_000_000)).expect(201);
        String leave = post(admin, "/v1/employees/" + id + "/leaves", body(
                "leave_type", "annual", "starts_on", "2027-07-05", "ends_on", "2027-07-06", "reason", "family"))
                .expect(201).id();
        post(admin, "/v1/leaves/" + leave + "/approve", null).expect(200);
        put(admin, "/v1/employees/" + id, with(body, "left_on", "2027-06-30")).expect(422, "has a leave after");
        post(admin, "/v1/leaves/" + leave + "/cancel", null).expect(200);
        put(admin, "/v1/employees/" + id, with(body, "left_on", "2027-06-30")).expect(200);
        assertEquals("2027-06-30",
                get(admin, "/v1/employees/" + id + "/contracts").data().get(0).get("ends_on").asText());
    }

    @Test
    @DisplayName("HR-04: a lecturer finishes their classes first")
    void lecturersFinishTheirClasses() {
        Campus campus = createCampus();
        createClass(campus.odd(), createCourse(campus.program(), 3), campus.lecturer(), 10, 1, 8);
        delete(admin, "/v1/employees/" + campus.lecturer()).expect(422, "still teaches a class");
    }

    @Test
    @DisplayName("HR-05: only an employee in a lecturer's position is a lecturer, with a NUPTK of their own")
    void lecturers() {
        String program = createProgram();
        String staff = createEmployee("staff");
        put(admin, "/v1/employees/" + staff + "/lecturer", lecturer(program)).expect(422, "isn't one of a lecturer");
        get(admin, "/v1/lecturers/" + staff).expect(404, "lecturer not found");
        Map<String, Object> data = lecturer(program);
        String lecturer = createEmployee("lecturer");
        put(admin, "/v1/employees/" + lecturer + "/lecturer", data).expect(200);
        put(admin, "/v1/employees/" + createEmployee("lecturer") + "/lecturer", data).expect(422, "with this NUPTK");
        put(admin, "/v1/employees/" + lecturer + "/lecturer", with(data, "nuptk", "12")).expect(400, "16 digits");
        assertEquals("profesor",
                put(admin, "/v1/employees/" + lecturer + "/lecturer", with(data, "academic_rank", "profesor"))
                        .expect(200).get("academic_rank").asText());
        assertEquals(1, get(admin, "/v1/lecturers?study_program_id=" + program).expect(200).get("total").asInt());
    }

    @Test
    @DisplayName("HR-06: everyone sees who teaches, only HR sees what is private")
    void privateDataStaysWithHr() {
        String lecturer = createLecturer(createProgram());
        String academic = signInAs(Role.ACADEMIC, null);
        get(academic, "/v1/employees/" + lecturer).expect(403);
        Answer answer = get(academic, "/v1/lecturers/" + lecturer).expect(200);
        assertFalse(answer.raw().contains("national_id_number"));
    }

    @Test
    @DisplayName("NTF-01, NTF-02: HR hears of a contract that ends soon, once, unless there is a new one")
    void endingContractsAreReported() {
        CLOCK.set(TestServer.START);
        String employee = createEmployee("staff");
        String renewed = createEmployee("staff");
        Map<String, Object> contract = body("contract_type", "fixed_term", "starts_on", "2027-01-01",
                "ends_on", "2027-06-20", "base_salary", 5_000_000);
        post(admin, "/v1/employees/" + employee + "/contracts", contract).expect(201);
        post(admin, "/v1/employees/" + renewed + "/contracts", contract).expect(201);
        post(admin, "/v1/employees/" + renewed + "/contracts", body(
                "contract_type", "permanent", "starts_on", "2027-06-21", "base_salary", 6_000_000)).expect(201);
        TestServer.APPLICATION.remind();
        TestServer.APPLICATION.remind();
        String hr = signInAs(Role.HR, null);
        String raw = get(hr, "/v1/notifications?limit=100").expect(200).raw();
        String name = get(admin, "/v1/employees/" + employee).get("full_name").asText();
        assertEquals(2, raw.split("The contract of " + name + " ends on 2027-06-20", -1).length);
        assertFalse(raw.contains("of " + get(admin, "/v1/employees/" + renewed).get("full_name").asText() + " ends"));
        assertEquals(0, get(signInAs(Role.FINANCE, null), "/v1/notifications").get("total").asInt());
        String id = get(hr, "/v1/notifications").rows().get(0).get("id").asText();
        post(hr, "/v1/notifications/" + id + "/read", null).expect(204);
        post(signInAs(Role.FINANCE, null), "/v1/notifications/" + id + "/read", null).expect(404);
    }
}
