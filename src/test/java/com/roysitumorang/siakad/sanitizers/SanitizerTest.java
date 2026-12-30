package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.Json;
import com.roysitumorang.siakad.models.User;
import com.roysitumorang.siakad.router.RequestBody;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules that sanitizers check on their own, one test per feature. */
class SanitizerTest {
    private static RequestBody body(Object... namesAndValues) {
        Map<String, Object> body = new LinkedHashMap<>();
        for (int index = 0; index < namesAndValues.length; index += 2) {
            body.put((String) namesAndValues[index], namesAndValues[index + 1]);
        }
        return RequestBody.parse(Json.toBytes(body));
    }

    private static void refuses(String expected, Runnable reading) {
        String message = assertThrows(ApplicationException.class, reading::run).getMessage();
        assertTrue(message.contains(expected), "expected \"" + expected + "\" in: " + message);
    }

    private static String base64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("USR-06: usernames and passwords")
    void users() {
        User.Input input = UserSanitizer.newUser(body(
                "username", "budi.s", "full_name", "Budi", "role", "hr", "password", base64("rahasia123")));
        assertEquals("rahasia123", input.password());
        refuses("password: must be 8 to 100 characters", () -> UserSanitizer.newUser(body(
                "username", "budi", "full_name", "Budi", "role", "hr", "password", base64("short"))));
        refuses("password: must be base64", () -> UserSanitizer.signIn(body("username", "budi", "password", "%%%")));
        refuses("username: must be 3 to 50 letters", () -> UserSanitizer.existingUser(body(
                "username", "budi s", "full_name", "Budi", "role", "hr")));
        refuses("role: must be one of admin, academic, finance, hr, staff, lecturer, student", () -> UserSanitizer.existingUser(body(
                "username", "budi", "full_name", "Budi", "role", "boss")));
    }

    @Test
    @DisplayName("HR-01, HR-03: employees are adults, and a fixed term has an end")
    void employees() {
        refuses("birth_date: an employee must be at least 18", () -> EmployeeSanitizer.employee(body(
                "position_id", UUID.randomUUID(), "employee_number", "1", "full_name", "Budi",
                "national_id_number", "1234567890123456", "birth_date", "2009-01-02", "phone", "1",
                "joined_on", "2027-01-01")));
        refuses("ends_on: is required for a fixed_term contract", () -> EmployeeSanitizer.contract(body(
                "contract_type", "fixed_term", "starts_on", "2027-01-01", "base_salary", 1)));
        refuses("ends_on: must be empty for a permanent contract", () -> EmployeeSanitizer.contract(body(
                "contract_type", "permanent", "starts_on", "2027-01-01", "ends_on", "2027-02-01", "base_salary", 1)));
    }

    @Test
    @DisplayName("ATT-01, LEV-01: roster dates and leaves")
    void attendance() {
        refuses("work_dates: must be dates", () -> AttendanceSanitizer.roster(body(
                "employee_id", UUID.randomUUID(), "shift_id", UUID.randomUUID(), "work_dates", List.of("tomorrow"))));
        refuses("work_dates: must be 1 to 31 dates", () -> AttendanceSanitizer.roster(body(
                "employee_id", UUID.randomUUID(), "shift_id", UUID.randomUUID(), "work_dates", List.of())));
        refuses("same year", () -> AttendanceSanitizer.leave(body(
                "leave_type", "annual", "starts_on", "2027-12-31", "ends_on", "2028-01-01", "reason", "x")));
    }

    @Test
    @DisplayName("PAY-06: a payroll is for one month")
    void payrolls() {
        assertEquals(YearMonth.of(2027, 5), PayrollSanitizer.month(body("year", 2027, "month", 5)));
        refuses("month: must be a whole number from 1 to 12", () -> PayrollSanitizer.month(body("year", 2027, "month", 13)));
    }

    @Test
    @DisplayName("MST-02, MST-03: scales go from the best to the worst and reach 0")
    void scales() {
        Map<String, Object> a = Map.of("letter", "A", "grade_point", 4, "minimum_score", 80);
        Map<String, Object> e = Map.of("letter", "E", "grade_point", 0, "minimum_score", 0);
        assertEquals(2, SettingSanitizer.gradeScales(body("grade_scales", List.of(a, e))).size());
        refuses("from the best grade to the worst", () -> SettingSanitizer.gradeScales(body("grade_scales", List.of(e, a))));
        refuses("must end at minimum_score 0", () -> SettingSanitizer.gradeScales(body("grade_scales", List.of(
                a, Map.of("letter", "E", "grade_point", 0, "minimum_score", 10)))));
        refuses("must end at minimum_gpa 0", () -> SettingSanitizer.creditLimits(body("credit_limits", List.of(
                Map.of("minimum_gpa", 3, "maximum_credits", 24)))));
    }

    @Test
    @DisplayName("ACD-01, ACD-02, ACD-05: programs, courses and semesters that make sense")
    void academicStructure() {
        refuses("code: must be 2 to 6 digits", () -> AcademicSanitizer.studyProgram(body("code", "IF")));
        refuses("must be at least 1 together", () -> AcademicSanitizer.course(body(
                "code", "A", "name", "A", "theory_credits", 0, "practice_credits", 0)));
        refuses("plan_ends_on: must not be before plan_starts_on", () -> AcademicSanitizer.period(body(
                "year", 2027, "term", "odd", "starts_on", "2027-08-01", "ends_on", "2028-01-31",
                "plan_starts_on", "2027-08-10", "plan_ends_on", "2027-08-09", "grading_ends_on", "2028-02-10")));
        refuses("courses: must name each course once", () -> {
            UUID id = UUID.randomUUID();
            AcademicSanitizer.curriculum(body("study_program_id", id, "name", "2027", "start_year", 2027, "courses",
                    List.of(Map.of("course_id", id, "semester", 1), Map.of("course_id", id, "semester", 2))));
        });
    }

    @Test
    @DisplayName("STU-06, FEE-03: how a study ends, and what finds a payment again")
    void studentsAndPayments() {
        refuses("must be dropped_out or resigned", () -> StudentSanitizer.leaving(body(
                "status", "graduated", "left_on", "2027-01-01", "reason", "x")));
        refuses("reference: is required unless the payment is in cash", () -> InvoiceSanitizer.payment(body(
                "method", "virtual_account", "amount", 5)));
    }

    @Test
    @DisplayName("GRD-01: assessments weigh 100 together, and a score is 0 to 100 with two decimals")
    void grades() {
        refuses("must weigh 100 together, not 90", () -> ClassSanitizer.assessments(body("assessments", List.of(
                Map.of("name", "UTS", "kind", "midterm_exam", "weight", 40),
                Map.of("name", "UAS", "kind", "final_exam", "weight", 50)))));
        UUID id = UUID.randomUUID();
        refuses("scores[0].score: must be a number from 0 to 100", () -> ClassSanitizer.scores(body(
                "scores", List.of(Map.of("enrollment_id", id, "score", 100.5)))));
        refuses("at most 2 decimals", () -> ClassSanitizer.scores(body(
                "scores", List.of(Map.of("enrollment_id", id, "score", 87.355)))));
        refuses("scores: must name each student once", () -> ClassSanitizer.scores(body("scores", List.of(
                Map.of("enrollment_id", id, "score", 1), Map.of("enrollment_id", id, "score", 2)))));
        assertEquals(new java.math.BigDecimal("87.35"), ClassSanitizer.scores(body(
                "scores", List.of(Map.of("enrollment_id", id, "score", 87.35)))).getFirst().score());
    }
}
