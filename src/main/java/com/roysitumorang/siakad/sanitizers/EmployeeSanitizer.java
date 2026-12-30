package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.models.Employee;
import com.roysitumorang.siakad.models.EmploymentContract;
import com.roysitumorang.siakad.models.Lecturer;
import com.roysitumorang.siakad.models.Position;
import com.roysitumorang.siakad.models.SalaryComponent;
import com.roysitumorang.siakad.router.RequestBody;
import java.time.LocalDate;

/** Reads the bodies of the position, employee, lecturer, contract and salary component routes. */
public final class EmployeeSanitizer {
    private EmployeeSanitizer() {
    }

    public static Position.Input position(RequestBody body) {
        Position.Input input = new Position.Input(
                body.text("name", 100), body.choice("job_type", Position.JobType.class));
        body.finish();
        return input;
    }

    public static Employee.Input employee(RequestBody body) {
        Employee.Input input = new Employee.Input(
                body.uuid("position_id"),
                body.text("employee_number", 30),
                body.text("full_name", 100),
                body.text("national_id_number", 16),
                body.date("birth_date"),
                body.text("phone", 30),
                body.optionalText("address", 500),
                body.date("joined_on"),
                body.optionalDate("left_on"));
        // HR-01
        body.require(
                input.nationalIdNumber() == null || input.nationalIdNumber().matches("\\d{16}"),
                "national_id_number",
                "must be 16 digits");
        body.require(
                input.birthDate() == null || input.joinedOn() == null
                        || !input.birthDate().plusYears(18).isAfter(input.joinedOn()),
                "birth_date",
                "an employee must be at least 18 on joined_on");
        body.require(
                input.leftOn() == null || input.joinedOn() == null || !input.leftOn().isBefore(input.joinedOn()),
                "left_on",
                "must not be before joined_on");
        body.finish();
        return input;
    }

    public static EmploymentContract.Input contract(RequestBody body) {
        EmploymentContract.Input input = new EmploymentContract.Input(
                body.choice("contract_type", EmploymentContract.Type.class),
                body.date("starts_on"),
                body.optionalDate("ends_on"),
                body.money("base_salary"));
        // HR-03
        boolean isFixedTerm = input.contractType() == EmploymentContract.Type.FIXED_TERM;
        body.require(
                input.contractType() == null || isFixedTerm == (input.endsOn() != null),
                "ends_on",
                isFixedTerm ? "is required for a fixed_term contract" : "must be empty for a permanent contract");
        body.require(
                input.endsOn() == null || input.startsOn() == null || !input.endsOn().isBefore(input.startsOn()),
                "ends_on",
                "must not be before starts_on");
        body.finish();
        return input;
    }

    public static LocalDate contractEnd(RequestBody body) {
        LocalDate endsOn = body.date("ends_on");
        body.finish();
        return endsOn;
    }

    public static Lecturer.Input lecturer(RequestBody body) {
        Lecturer.Input input = new Lecturer.Input(
                body.uuid("study_program_id"),
                body.optionalText("nuptk", 16),
                body.optionalText("nidn", 10),
                body.choice("lecturer_type", Lecturer.Type.class),
                body.choice("academic_rank", Lecturer.Rank.class),
                body.choice("highest_degree", Lecturer.HighestDegree.class),
                body.optionalText("certificate_number", 50));
        // HR-05
        body.require(input.nuptk() == null || input.nuptk().matches("\\d{16}"), "nuptk", "must be 16 digits");
        body.require(input.nidn() == null || input.nidn().matches("\\d{10}"), "nidn", "must be 10 digits");
        body.finish();
        return input;
    }

    public static SalaryComponent.Input component(RequestBody body) {
        SalaryComponent.Input input = new SalaryComponent.Input(
                body.text("name", 100),
                body.choice("kind", SalaryComponent.Kind.class),
                body.choice("calculation", SalaryComponent.Calculation.class),
                body.number("amount", 1, 1_000_000_000));
        body.finish();
        return input;
    }
}
