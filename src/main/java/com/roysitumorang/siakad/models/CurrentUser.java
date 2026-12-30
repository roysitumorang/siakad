package com.roysitumorang.siakad.models;

import com.roysitumorang.siakad.helper.ApplicationException;
import java.util.UUID;

/** Who sent the request. An account belongs to an employee, to a student, or to neither. */
public record CurrentUser(UUID id, Role role, UUID employeeId, UUID studentId, UUID tokenId) {
    /** The employee behind the account, for "my attendance", "my leaves" and "my classes". */
    public UUID requireEmployeeId() {
        if (employeeId == null) {
            throw ApplicationException.ruleBroken("your account isn't linked to an employee");
        }
        return employeeId;
    }

    /** The student behind the account, for "my study plan" and "my invoices". */
    public UUID requireStudentId() {
        if (studentId == null) {
            throw ApplicationException.ruleBroken("your account isn't linked to a student");
        }
        return studentId;
    }
}
