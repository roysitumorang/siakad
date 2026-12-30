# Employees

Who works for the university, as what, under which contract, and what a lecturer needs besides.

## Words

- **Position**: a job such as "Librarian", with a **job type**: `lecturer` (dosen) or `staff` (tenaga kependidikan).
- **Contract**: `permanent` (no end) or `fixed_term`, with the base salary. The payroll reads it.
- **Lecturer**: an employee with the data of one: home program, NUPTK, type (`permanent`, `non_permanent`), academic rank (`none`, `asisten_ahli`, `lektor`, `lektor_kepala`, `profesor`), highest degree, and the number of the certificate (serdos). The NUPTK took the place of the NIDN as the number of new registrations; the old one can be kept in `nidn`.

## Rules

- **HR-01** An employee number and a national id number (NIK, 16 digits) belong to one employee. An employee is at least 18 when they join.
- **HR-02** A position with employees keeps its job type and can't be deleted.
- **HR-03** An employee has one contract at a time; PostgreSQL refuses periods that overlap. A fixed term has an end, a permanent contract doesn't, until it is ended.
- **HR-04** Setting the last working day (`left_on`) ends the running contract on that day, so the pay stops with it. It is refused while the employee has a leave or a new contract after it, or teaches a class that isn't graded. The same goes for deleting. Their account stays: an admin deletes it.
- **HR-05** Only an employee whose position has the job type `lecturer` becomes a lecturer. A NUPTK is 16 digits, a NIDN 10, and each belongs to one lecturer.
- **HR-06** Only HR sees employees' private data. Everyone sees `/v1/lecturers`: who teaches, their program and rank.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/positions` | admin, hr | filter: `q` |
| `POST /v1/positions` | admin, hr | `name`, `job_type` |
| `PUT /v1/positions/{id}` | admin, hr | like creating |
| `DELETE /v1/positions/{id}` | admin, hr | HR-02 |
| `GET /v1/employees` | admin, hr | filters: `q`, `position_id` |
| `POST /v1/employees` | admin, hr | see the example |
| `GET /v1/employees/{id}` | admin, hr | one employee |
| `PUT /v1/employees/{id}` | admin, hr | like creating, with `left_on` |
| `DELETE /v1/employees/{id}` | admin, hr | an employee typed in by mistake; use `left_on` for one who leaves |
| `PUT /v1/employees/{id}/lecturer` | admin, hr | `study_program_id`, `nuptk`, `nidn`, `lecturer_type`, `academic_rank`, `highest_degree`, `certificate_number` |
| `GET /v1/lecturers` | everyone signed in | filters: `q`, `study_program_id` |
| `GET /v1/lecturers/{id}` | everyone signed in | one lecturer, by the employee's id |
| `GET /v1/employees/{id}/contracts` | admin, hr | the newest first |
| `POST /v1/employees/{id}/contracts` | admin, hr | `contract_type`, `starts_on`, `ends_on`, `base_salary` |
| `PUT /v1/contracts/{id}/end` | admin, hr | `ends_on`: the last day |
| `GET /v1/employees/{id}/salary_components` | admin, hr | allowances and deductions, see 06-payroll.md |
| `POST /v1/employees/{id}/salary_components` | admin, hr | `name`, `kind`, `calculation`, `amount` |
| `DELETE /v1/salary_components/{id}` | admin, hr | from the next calculation on |

## Example

```json
POST /v1/employees
{"position_id": "…", "employee_number": "E-014", "full_name": "Budi Santoso",
 "national_id_number": "1271012345670001", "birth_date": "1990-01-31", "phone": "081234567890",
 "joined_on": "2027-01-04"}
```

## Where to look

`EmployeeController` → `EmployeeSanitizer` → `EmployeeService` → `EmployeeRepository`. Tables: `positions`, `employees`, `lecturers`, `employment_contracts`, `salary_components`. Tests: `EmployeeApiTest`, `EmployeeRulesTest`, and `ClassApiTest` for lecturers who teach.
