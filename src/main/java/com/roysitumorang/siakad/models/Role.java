package com.roysitumorang.siakad.models;

/** What a user may do. Each route lists its roles; docs/specs/01-users.md has the table. */
public enum Role implements TextValue {
    /** Everything, including accounts, settings and approving the payroll. */
    ADMIN,
    /** The academic office (BAAK): programs, courses, students, classes, graduations. */
    ACADEMIC,
    /** Tuition: rates, invoices, payments. */
    FINANCE,
    /** Employees, lecturers, attendance, leaves and payroll. */
    HR,
    /** Their own attendance, leaves and payslips. */
    STAFF,
    /** What staff does, and their own classes, grades and advisees. */
    LECTURER,
    /** Their own study plans, results and invoices. */
    STUDENT
}
