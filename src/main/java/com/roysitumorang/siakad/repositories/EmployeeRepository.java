package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Employee;
import com.roysitumorang.siakad.models.EmploymentContract;
import com.roysitumorang.siakad.models.Lecturer;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Position;
import com.roysitumorang.siakad.models.SalaryComponent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables positions, employees, lecturers, employment_contracts and salary_components. */
public final class EmployeeRepository {
    private static final String COLUMNS = """
            employees.id, employees.position_id, positions.name AS position_name, positions.job_type
            , employees.employee_number, employees.full_name, employees.national_id_number, employees.birth_date
            , employees.phone, employees.address, employees.joined_on, employees.left_on, employees.created_at
            , employees.updated_at""";
    private static final String JOINS = "JOIN positions ON positions.id = employees.position_id";
    private static final PageQuery PAGE =
            new PageQuery("employees", COLUMNS, JOINS, "employees.full_name, employees.id");
    private static final PageQuery POSITION_PAGE = new PageQuery(
            "positions",
            "positions.id, positions.name, positions.job_type, positions.created_at, positions.updated_at",
            "",
            "positions.name, positions.id");
    private static final String CONTRACT_COLUMNS = """
            id, employee_id, contract_type, lower(valid_during) AS starts_on, upper(valid_during) - 1 AS ends_on
            , base_salary, created_at, updated_at""";
    private static final String LECTURER_COLUMNS = """
            employees.id, employees.full_name, employees.left_on, lecturers.study_program_id
            , study_programs.name AS study_program_name, lecturers.nuptk, lecturers.nidn, lecturers.lecturer_type
            , lecturers.academic_rank, lecturers.highest_degree, lecturers.certificate_number""";
    private static final String LECTURER_JOINS = """
            JOIN lecturers ON lecturers.employee_id = employees.id
            JOIN study_programs ON study_programs.id = lecturers.study_program_id""";
    private static final PageQuery LECTURER_PAGE =
            new PageQuery("employees", LECTURER_COLUMNS, LECTURER_JOINS, "employees.full_name, employees.id");
    private static final String COMPONENT_COLUMNS =
            "id, employee_id, name, kind, calculation, amount, created_at, updated_at";

    /** A contract to warn about. */
    public record EndingContract(UUID id, String employeeName, LocalDate endsOn) {
    }

    // positions

    public Page<Position> findPositions(SqlSession session, String keyword, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .add("positions.deleted_at IS NULL")
                .addKeyword("positions.name", keyword);
        return POSITION_PAGE.find(session, conditions, page, EmployeeRepository::mapPosition);
    }

    public Optional<Position> findPosition(SqlSession session, UUID id) {
        return session.findOne(
                EmployeeRepository::mapPosition,
                "SELECT id, name, job_type, created_at, updated_at FROM positions WHERE id = $1 AND deleted_at IS NULL",
                id);
    }

    public UUID insertPosition(SqlSession session, Position.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO positions (name, job_type, created_by, created_at, updated_by, updated_at)
                VALUES ($1, $2, $3, $4, $3, $4)
                RETURNING id""",
                input.name(), input.jobType(), createdBy, now);
    }

    public void updatePosition(SqlSession session, UUID id, Position.Input input, UUID updatedBy, Instant now) {
        session.execute(
                "UPDATE positions SET name = $1, job_type = $2, updated_by = $3, updated_at = $4 WHERE id = $5",
                input.name(), input.jobType(), updatedBy, now, id);
    }

    public void deletePosition(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "positions", "position", id, deletedBy, now);
    }

    public boolean hasEmployees(SqlSession session, UUID positionId) {
        return session.findOne(
                row -> true,
                "SELECT id FROM employees WHERE position_id = $1 AND deleted_at IS NULL LIMIT 1",
                positionId).isPresent();
    }

    // employees

    public Page<Employee> findEmployees(SqlSession session, Employee.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .add("employees.deleted_at IS NULL")
                .addIfPresent("employees.position_id = ?", filter.positionId())
                .addKeyword("employees.full_name", filter.keyword());
        return PAGE.find(session, conditions, page, EmployeeRepository::map);
    }

    public Optional<Employee> findEmployee(SqlSession session, UUID id) {
        return session.findOne(
                EmployeeRepository::map,
                "SELECT " + COLUMNS + " FROM employees " + JOINS
                        + " WHERE employees.id = $1 AND employees.deleted_at IS NULL",
                id);
    }

    public UUID insert(SqlSession session, Employee.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                row -> row.uuid("id"),
                """
                INSERT INTO employees (
                    position_id, employee_number, full_name, national_id_number, birth_date, phone, address
                    , joined_on, left_on, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $10, $11)
                RETURNING id""",
                input.positionId(), input.employeeNumber(), input.fullName(), input.nationalIdNumber(),
                input.birthDate(), input.phone(), input.address(), input.joinedOn(), input.leftOn(), createdBy, now);
    }

    public void update(SqlSession session, UUID id, Employee.Input input, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE employees SET
                    position_id = $1, employee_number = $2, full_name = $3, national_id_number = $4, birth_date = $5
                    , phone = $6, address = $7, joined_on = $8, left_on = $9, updated_by = $10, updated_at = $11
                WHERE id = $12""",
                input.positionId(), input.employeeNumber(), input.fullName(), input.nationalIdNumber(),
                input.birthDate(), input.phone(), input.address(), input.joinedOn(), input.leftOn(), updatedBy, now, id);
    }

    public void delete(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "employees", "employee", id, deletedBy, now);
    }

    // contracts

    public List<EmploymentContract> findContracts(SqlSession session, UUID employeeId) {
        return session.findAll(
                EmployeeRepository::mapContract,
                "SELECT " + CONTRACT_COLUMNS
                        + " FROM employment_contracts WHERE employee_id = $1 ORDER BY valid_during DESC",
                employeeId);
    }

    /** Every contract with at least one day from {@code from} to {@code until}. */
    public List<EmploymentContract> findContractsDuring(SqlSession session, LocalDate from, LocalDate until) {
        return session.findAll(
                EmployeeRepository::mapContract,
                "SELECT " + CONTRACT_COLUMNS + """
                 FROM employment_contracts
                WHERE valid_during && daterange($1, $2, '[]')
                ORDER BY employee_id, valid_during""",
                from, until);
    }

    public EmploymentContract insertContract(
            SqlSession session, UUID employeeId, EmploymentContract.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                EmployeeRepository::mapContract,
                """
                INSERT INTO employment_contracts (
                    employee_id, contract_type, valid_during, base_salary, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, daterange($3, $4, '[]'), $5, $6, $7, $6, $7)
                RETURNING """ + " " + CONTRACT_COLUMNS,
                employeeId, input.contractType(), input.startsOn(), input.endsOn(), input.baseSalary(), createdBy, now);
    }

    /** Changes the last day of a contract: how a permanent contract ends. */
    public Optional<EmploymentContract> endContract(
            SqlSession session, UUID id, LocalDate endsOn, UUID updatedBy, Instant now) {
        return session.findOne(
                EmployeeRepository::mapContract,
                """
                UPDATE employment_contracts SET
                    valid_during = daterange(lower(valid_during), $1::date, '[]'), updated_by = $2, updated_at = $3
                WHERE id = $4 AND lower(valid_during) <= $1
                RETURNING """ + " " + CONTRACT_COLUMNS,
                endsOn, updatedBy, now, id);
    }

    public boolean hasContractAfter(SqlSession session, UUID employeeId, LocalDate date) {
        return session.findOne(
                row -> true,
                "SELECT id FROM employment_contracts WHERE employee_id = $1 AND lower(valid_during) > $2 LIMIT 1",
                employeeId, date).isPresent();
    }

    /** Ends the contract that runs on {@code lastDay} on that day. */
    public void endRunningContract(SqlSession session, UUID employeeId, LocalDate lastDay, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE employment_contracts SET
                    valid_during = daterange(lower(valid_during), $1::date, '[]'), updated_by = $2, updated_at = $3
                WHERE employee_id = $4 AND valid_during @> $1::date""",
                lastDay, updatedBy, now, employeeId);
    }

    /** The fixed-term contracts of working employees that end from {@code from} to {@code until}, with nothing after. */
    public List<EndingContract> findEndingContracts(SqlSession session, LocalDate from, LocalDate until) {
        return session.findAll(
                row -> new EndingContract(row.uuid("id"), row.text("full_name"), row.date("ends_on")),
                """
                SELECT employment_contracts.id, employees.full_name, upper(valid_during) - 1 AS ends_on
                FROM employment_contracts
                JOIN employees ON employees.id = employment_contracts.employee_id
                WHERE contract_type = 'fixed_term'
                    AND upper(valid_during) - 1 BETWEEN $1 AND $2
                    AND employees.deleted_at IS NULL
                    AND employees.left_on IS NULL
                    AND NOT EXISTS (
                        SELECT 1 FROM employment_contracts AS later
                        WHERE later.employee_id = employees.id AND lower(later.valid_during) >= upper(employment_contracts.valid_during)
                    )
                ORDER BY ends_on, employment_contracts.id""",
                from, until);
    }

    // what an employee still has to do

    public boolean hasLeaveAfter(SqlSession session, UUID employeeId, LocalDate date) {
        return session.findOne(
                row -> true,
                """
                SELECT id FROM leaves
                WHERE employee_id = $1 AND status IN ('pending', 'approved') AND ends_on > $2
                LIMIT 1""",
                employeeId, date).isPresent();
    }

    /** True when the employee teaches a class that isn't graded yet. */
    public boolean hasOpenClasses(SqlSession session, UUID employeeId) {
        return session.findOne(
                row -> true,
                """
                SELECT classes.id
                FROM class_lecturers
                JOIN classes ON classes.id = class_lecturers.class_id
                JOIN academic_periods ON academic_periods.id = classes.period_id
                WHERE class_lecturers.lecturer_id = $1 AND classes.graded_at IS NULL AND academic_periods.closed_at IS NULL
                LIMIT 1""",
                employeeId).isPresent();
    }

    // lecturers

    public Page<Lecturer> findLecturers(SqlSession session, Lecturer.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .add("employees.deleted_at IS NULL")
                .add("employees.id IN (SELECT employee_id FROM lecturers)")
                .addKeyword("employees.full_name", filter.keyword());
        if (filter.studyProgramId() != null) {
            conditions.add(
                    "employees.id IN (SELECT employee_id FROM lecturers WHERE study_program_id = ?)",
                    filter.studyProgramId());
        }
        return LECTURER_PAGE.find(session, conditions, page, EmployeeRepository::mapLecturer);
    }

    public Optional<Lecturer> findLecturer(SqlSession session, UUID employeeId) {
        return session.findOne(
                EmployeeRepository::mapLecturer,
                "SELECT " + LECTURER_COLUMNS + " FROM employees " + LECTURER_JOINS
                        + " WHERE employees.id = $1 AND employees.deleted_at IS NULL",
                employeeId);
    }

    public void saveLecturer(SqlSession session, UUID employeeId, Lecturer.Input input, UUID updatedBy, Instant now) {
        session.execute(
                """
                INSERT INTO lecturers (
                    employee_id, study_program_id, nuptk, nidn, lecturer_type, academic_rank, highest_degree
                    , certificate_number, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
                ON CONFLICT (employee_id) DO UPDATE SET
                    study_program_id = excluded.study_program_id, nuptk = excluded.nuptk, nidn = excluded.nidn
                    , lecturer_type = excluded.lecturer_type, academic_rank = excluded.academic_rank
                    , highest_degree = excluded.highest_degree, certificate_number = excluded.certificate_number
                    , updated_by = excluded.updated_by, updated_at = excluded.updated_at""",
                employeeId, input.studyProgramId(), input.nuptk(), input.nidn(), input.lecturerType(),
                input.academicRank(), input.highestDegree(), input.certificateNumber(), updatedBy, now);
    }

    private static Lecturer mapLecturer(ResultRow row) {
        return new Lecturer(
                row.uuid("id"),
                row.text("full_name"),
                row.uuid("study_program_id"),
                row.text("study_program_name"),
                row.text("nuptk"),
                row.text("nidn"),
                row.choice("lecturer_type", Lecturer.Type.class),
                row.choice("academic_rank", Lecturer.Rank.class),
                row.choice("highest_degree", Lecturer.HighestDegree.class),
                row.text("certificate_number"),
                row.date("left_on"));
    }

    // salary components

    public List<SalaryComponent> findComponents(SqlSession session, UUID employeeId) {
        return session.findAll(
                EmployeeRepository::mapComponent,
                "SELECT " + COMPONENT_COLUMNS
                        + " FROM salary_components WHERE employee_id = $1 AND deleted_at IS NULL ORDER BY id",
                employeeId);
    }

    public List<SalaryComponent> findAllComponents(SqlSession session) {
        return session.findAll(
                EmployeeRepository::mapComponent,
                "SELECT " + COMPONENT_COLUMNS + " FROM salary_components WHERE deleted_at IS NULL ORDER BY id");
    }

    public SalaryComponent insertComponent(
            SqlSession session, UUID employeeId, SalaryComponent.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                EmployeeRepository::mapComponent,
                """
                INSERT INTO salary_components (
                    employee_id, name, kind, calculation, amount, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $7, $6, $7)
                RETURNING """ + " " + COMPONENT_COLUMNS,
                employeeId, input.name(), input.kind(), input.calculation(), input.amount(), createdBy, now);
    }

    public void deleteComponent(SqlSession session, UUID id, UUID deletedBy, Instant now) {
        SoftDeletion.delete(session, "salary_components", "salary component", id, deletedBy, now);
    }

    private static Position mapPosition(ResultRow row) {
        return new Position(
                row.uuid("id"),
                row.text("name"),
                row.choice("job_type", Position.JobType.class),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static Employee map(ResultRow row) {
        return new Employee(
                row.uuid("id"),
                row.uuid("position_id"),
                row.text("position_name"),
                row.choice("job_type", Position.JobType.class),
                row.text("employee_number"),
                row.text("full_name"),
                row.text("national_id_number"),
                row.date("birth_date"),
                row.text("phone"),
                row.text("address"),
                row.date("joined_on"),
                row.date("left_on"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static EmploymentContract mapContract(ResultRow row) {
        return new EmploymentContract(
                row.uuid("id"),
                row.uuid("employee_id"),
                row.choice("contract_type", EmploymentContract.Type.class),
                row.date("starts_on"),
                row.date("ends_on"),
                row.number("base_salary"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static SalaryComponent mapComponent(ResultRow row) {
        return new SalaryComponent(
                row.uuid("id"),
                row.uuid("employee_id"),
                row.text("name"),
                row.choice("kind", SalaryComponent.Kind.class),
                row.choice("calculation", SalaryComponent.Calculation.class),
                row.number("amount"),
                row.time("created_at"),
                row.time("updated_at"));
    }
}
