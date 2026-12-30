package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Student(
        UUID id,
        String studentNumber,
        String fullName,
        String nationalIdNumber,
        String birthPlace,
        LocalDate birthDate,
        Gender gender,
        String motherName,
        String email,
        String phone,
        String address,
        UUID studyProgramId,
        String studyProgramName,
        UUID curriculumId,
        UUID entryPeriodId,
        String entryPeriodCode,
        EntryPath entryPath,
        UUID advisorId,
        String advisorName,
        int tuitionGroup,
        Status status,
        LocalDate leftOn,
        String leavingReason,
        Instant createdAt,
        Instant updatedAt) {

    public enum Gender implements TextValue { MALE, FEMALE }

    /** SNBP, SNBT, seleksi mandiri, and from another university. */
    public enum EntryPath implements TextValue { SNBP, SNBT, INDEPENDENT, TRANSFER }

    public enum Status implements TextValue { ACTIVE, GRADUATED, DROPPED_OUT, RESIGNED }

    /** What the student may change about themselves, and the office about everyone. */
    public record Contact(String email, String phone, String address) {
    }

    /** @param password the first password of an account for the student, or null for no account */
    public record Input(
            String fullName,
            String nationalIdNumber,
            String birthPlace,
            LocalDate birthDate,
            Gender gender,
            String motherName,
            Contact contact,
            UUID studyProgramId,
            UUID curriculumId,
            UUID entryPeriodId,
            EntryPath entryPath,
            UUID advisorId,
            int tuitionGroup,
            String password) {
    }

    /** The end of a study without a diploma. */
    public record Leaving(Status status, LocalDate leftOn, String reason) {
    }

    public record Filter(String keyword, UUID studyProgramId, Status status, UUID advisorId) {
    }

    /** STU-05: for those who help the student but don't keep the records. Banks ask for a mother's name too. */
    public Student withoutPrivateData() {
        return new Student(
                id, studentNumber, fullName, null, null, null, gender, null, email, phone, null, studyProgramId,
                studyProgramName, curriculumId, entryPeriodId, entryPeriodCode, entryPath, advisorId, advisorName,
                tuitionGroup, status, leftOn, leavingReason, createdAt, updatedAt);
    }

    /** STU-01: 27 for the year 2027, the code of the program, and the serial number: 27551010001. */
    public static String numberOf(int entryYear, String programCode, int serialNumber) {
        return String.format("%02d%s%04d", entryYear % 100, programCode, serialNumber);
    }
}
