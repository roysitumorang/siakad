package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.Employee;
import com.roysitumorang.siakad.models.EmploymentContract;
import com.roysitumorang.siakad.models.Lecturer;
import com.roysitumorang.siakad.models.Notification;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.Position;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.SalaryComponent;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.EmployeeRepository;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Positions, employees, lecturers, contracts and salary components. Rules: docs/specs/05-employees.md. */
public final class EmployeeService {
    private final Database database;
    private final EmployeeRepository employeeRepository;
    private final SettingRepository settingRepository;
    private final NotificationService notificationService;
    private final CampusClock clock;

    public EmployeeService(
            Database database,
            EmployeeRepository employeeRepository,
            SettingRepository settingRepository,
            NotificationService notificationService,
            CampusClock clock) {
        this.database = database;
        this.employeeRepository = employeeRepository;
        this.settingRepository = settingRepository;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    public Page<Position> findPositions(String keyword, PageRequest page) {
        return employeeRepository.findPositions(database, keyword, page);
    }

    public Position findPosition(UUID id) {
        return employeeRepository.findPosition(database, id)
                .orElseThrow(() -> ApplicationException.notFound("position"));
    }

    public Position createPosition(Position.Input input, UUID createdBy) {
        return findPosition(employeeRepository.insertPosition(database, input, createdBy, clock.now()));
    }

    public Position updatePosition(UUID id, Position.Input input, UUID updatedBy) {
        Position position = findPosition(id);
        // HR-02: lecturers would silently stop being lecturers
        if (position.jobType() != input.jobType() && employeeRepository.hasEmployees(database, id)) {
            throw ApplicationException.ruleBroken("the job type can't change while the position has employees");
        }
        employeeRepository.updatePosition(database, id, input, updatedBy, clock.now());
        return findPosition(id);
    }

    public void deletePosition(UUID id, UUID deletedBy) {
        if (employeeRepository.hasEmployees(database, id)) {
            throw ApplicationException.ruleBroken("the position still has employees");
        }
        employeeRepository.deletePosition(database, id, deletedBy, clock.now());
    }

    public Page<Employee> findEmployees(Employee.Filter filter, PageRequest page) {
        return employeeRepository.findEmployees(database, filter, page);
    }

    public Employee findEmployee(UUID id) {
        return employeeRepository.findEmployee(database, id)
                .orElseThrow(() -> ApplicationException.notFound("employee"));
    }

    public Employee create(Employee.Input input, UUID createdBy) {
        findPosition(input.positionId());
        return findEmployee(employeeRepository.insert(database, input, createdBy, clock.now()));
    }

    public Employee update(UUID id, Employee.Input input, UUID updatedBy) {
        Employee employee = findEmployee(id);
        findPosition(input.positionId());
        database.inTransaction(transaction -> {
            if (input.leftOn() != null && !input.leftOn().equals(employee.leftOn())) {
                endEmployment(transaction, id, input.leftOn(), updatedBy);
            }
            employeeRepository.update(transaction, id, input, updatedBy, clock.now());
            return null;
        });
        return findEmployee(id);
    }

    /** HR-04: nobody leaves with a leave or a class still open, and the pay stops with the last working day. */
    private void endEmployment(SqlSession transaction, UUID id, LocalDate lastDay, UUID updatedBy) {
        if (employeeRepository.hasLeaveAfter(transaction, id, lastDay)) {
            throw ApplicationException.ruleBroken("the employee has a leave after the last working day");
        }
        requireNoOpenClasses(transaction, id);
        if (employeeRepository.hasContractAfter(transaction, id, lastDay)) {
            throw ApplicationException.ruleBroken("the employee has a contract that starts after the last working day");
        }
        employeeRepository.endRunningContract(transaction, id, lastDay, updatedBy, clock.now());
    }

    public void delete(UUID id, UUID deletedBy) {
        if (employeeRepository.hasLeaveAfter(database, id, clock.today())) {
            throw ApplicationException.ruleBroken("the employee still has a leave planned");
        }
        requireNoOpenClasses(database, id);
        employeeRepository.delete(database, id, deletedBy, clock.now());
    }

    private void requireNoOpenClasses(SqlSession session, UUID id) {
        if (employeeRepository.hasOpenClasses(session, id)) {
            throw ApplicationException.ruleBroken("the employee still teaches a class that isn't graded");
        }
    }

    public List<EmploymentContract> findContracts(UUID employeeId) {
        findEmployee(employeeId);
        return employeeRepository.findContracts(database, employeeId);
    }

    /** HR-03: PostgreSQL refuses a contract that overlaps another one of the employee. */
    public EmploymentContract createContract(UUID employeeId, EmploymentContract.Input input, UUID createdBy) {
        findEmployee(employeeId);
        return employeeRepository.insertContract(database, employeeId, input, createdBy, clock.now());
    }

    public EmploymentContract endContract(UUID id, LocalDate endsOn, UUID updatedBy) {
        return employeeRepository.endContract(database, id, endsOn, updatedBy, clock.now())
                .orElseThrow(() -> ApplicationException.ruleBroken(
                        "there is no such contract, or it starts after that date"));
    }

    public List<SalaryComponent> findComponents(UUID employeeId) {
        findEmployee(employeeId);
        return employeeRepository.findComponents(database, employeeId);
    }

    public SalaryComponent createComponent(UUID employeeId, SalaryComponent.Input input, UUID createdBy) {
        findEmployee(employeeId);
        return employeeRepository.insertComponent(database, employeeId, input, createdBy, clock.now());
    }

    public void deleteComponent(UUID id, UUID deletedBy) {
        employeeRepository.deleteComponent(database, id, deletedBy, clock.now());
    }

    /** NTF-01: runs every day. */
    public void remindEndingContracts() {
        LocalDate until = clock.today().plusDays(settingRepository.find(database).reminderDays());
        for (EmployeeRepository.EndingContract contract :
                employeeRepository.findEndingContracts(database, clock.today(), until)) {
            notificationService.notifyOnce(database, new Notification.Input(
                    Role.HR,
                    Notification.Kind.CONTRACT_ENDING,
                    "The contract of " + contract.employeeName() + " ends",
                    "The contract of " + contract.employeeName() + " ends on " + contract.endsOn() + ".",
                    contract.id(),
                    contract.endsOn().toString()));
        }
    }

    public Page<Lecturer> findLecturers(Lecturer.Filter filter, PageRequest page) {
        return employeeRepository.findLecturers(database, filter, page);
    }

    public Lecturer findLecturer(UUID id) {
        return employeeRepository.findLecturer(database, id)
                .orElseThrow(() -> ApplicationException.notFound("lecturer"));
    }

    /** HR-05: makes the employee a lecturer, or changes their lecturer's data. */
    public Lecturer saveLecturer(UUID employeeId, Lecturer.Input input, UUID updatedBy) {
        if (findEmployee(employeeId).jobType() != Position.JobType.LECTURER) {
            throw ApplicationException.ruleBroken("the employee's position isn't one of a lecturer");
        }
        employeeRepository.saveLecturer(database, employeeId, input, updatedBy, clock.now());
        return findLecturer(employeeId);
    }

}
