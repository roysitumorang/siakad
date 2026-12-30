package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.helper.ApplicationException;
import io.vertx.pgclient.PgException;
import java.util.Map;
import java.util.Objects;

/**
 * Turns a broken constraint of the database into a message for the caller. The constraints are the last word on
 * these rules: two requests at the same moment can both pass a check in Java, but not the constraint.
 */
final class ConstraintMessages {
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String EXCLUSION_VIOLATION = "23P01";

    private static final Map<String, String> MESSAGES = Map.ofEntries(
            Map.entry("users_username_key", "username is already in use"),
            Map.entry("users_employee_id_key", "this employee already has an account"),
            Map.entry("positions_name_key", "a position with this name already exists"),
            Map.entry("employees_employee_number_key", "an employee with this number already exists"),
            Map.entry("employees_national_id_number_key", "an employee with this national id number already exists"),
            Map.entry("employment_contracts_overlap", "the employee already has a contract in that period"),
            Map.entry("shifts_name_key", "a shift with this name already exists"),
            Map.entry("attendances_work_date_key", "the employee already has a shift on that date"),
            Map.entry("salary_components_name_key", "the employee already has a salary component with this name"),
            Map.entry("payrolls_period_key", "the payroll of this month already exists"),
            Map.entry("users_student_id_key", "this student already has an account"),
            Map.entry("users_person_check", "the account must belong to a student, a lecturer or an employee, as its role says"),
            Map.entry("leaves_overlap", "the employee already has a leave in that period"),
            Map.entry("lecturers_nuptk_key", "a lecturer with this NUPTK already exists"),
            Map.entry("lecturers_nidn_key", "a lecturer with this NIDN already exists"),
            Map.entry("faculties_code_key", "a faculty with this code already exists"),
            Map.entry("faculties_name_key", "a faculty with this name already exists"),
            Map.entry("study_programs_code_key", "a study program with this code already exists"),
            Map.entry("study_programs_name_key", "a study program with this degree and name already exists"),
            Map.entry("courses_code_key", "a course with this code already exists"),
            Map.entry("curricula_name_key", "the study program already has a curriculum with this name"),
            Map.entry("rooms_code_key", "a room with this code already exists"),
            Map.entry("academic_periods_term_key", "this semester already exists"),
            Map.entry("academic_periods_overlap", "another semester has some of these days"),
            Map.entry("students_national_id_number_key", "this person already studies in the program"),
            Map.entry("student_semesters_period_key", "the student already has a status in this semester"),
            Map.entry("tuition_rates_group_key", "this tuition rate already exists"),
            Map.entry("invoices_period_key", "the student already has an invoice for this semester"),
            Map.entry("invoices_paid_amount_check", "this is more than is still owed"),
            Map.entry("payments_reference_key", "a payment with this reference was already written down"),
            Map.entry("classes_name_key", "the course already has a class with this name in the semester"),
            Map.entry("classes_seats_check", "the class is full"),
            Map.entry("class_meetings_room_overlap", "the room has another class at that time"),
            Map.entry("lecturer_schedules_overlap", "a lecturer has another class at that time"),
            Map.entry("study_plans_period_key", "the student already has a study plan for this semester"),
            Map.entry("enrollments_course_key", "the study plan already has this course"),
            Map.entry("class_sessions_number_key", "the class already has a session with this number"),
            Map.entry("assessments_name_key", "two assessments have the same name"),
            Map.entry("graduations_student_key", "the student already asked to graduate"),
            Map.entry("graduations_diploma_number_key", "this diploma number was already given out"));

    private ConstraintMessages() {
    }

    static RuntimeException translate(PgException error) {
        String message = MESSAGES.get(Objects.requireNonNullElse(error.getConstraint(), ""));
        if (message != null) {
            return ApplicationException.ruleBroken(message);
        }
        return switch (error.getSqlState()) {
            case FOREIGN_KEY_VIOLATION -> ApplicationException.ruleBroken("refers to a record that doesn't exist");
            case UNIQUE_VIOLATION, EXCLUSION_VIOLATION -> ApplicationException.ruleBroken("already exists");
            default -> new IllegalStateException("the database refused: " + error.getMessage(), error);
        };
    }
}
