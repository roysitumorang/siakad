package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A program (prodi) and what it asks of a student who wants to graduate. */
public record StudyProgram(
        UUID id,
        UUID facultyId,
        String facultyName,
        String code,
        String name,
        Degree degree,
        UUID headId,
        String headName,
        int requiredCredits,
        BigDecimal minimumGpa,
        int normalSemesters,
        Accreditation accreditation,
        LocalDate accreditationExpiresOn,
        Instant createdAt,
        Instant updatedAt) {

    public enum Degree implements TextValue {
        D3, D4, S1, S2, S3, PROFESSION;

        /** Diploma and bachelor; the averages of the others are judged more strictly. */
        public boolean isUndergraduate() {
            return this == D3 || this == D4 || this == S1;
        }
    }

    /** Belum, terakreditasi pertama, terakreditasi, and unggul. */
    public enum Accreditation implements TextValue { NONE, PROVISIONAL, ACCREDITED, EXCELLENT }

    public record Input(
            UUID facultyId,
            String code,
            String name,
            Degree degree,
            UUID headId,
            int requiredCredits,
            BigDecimal minimumGpa,
            int normalSemesters,
            Accreditation accreditation,
            LocalDate accreditationExpiresOn) {
    }

    public record Filter(String keyword, UUID facultyId) {
    }

    /** GRA-02: only an accredited program may graduate students. */
    public boolean isAccreditedOn(LocalDate date) {
        return accreditation != Accreditation.NONE
                && accreditationExpiresOn != null && !date.isAfter(accreditationExpiresOn);
    }
}
