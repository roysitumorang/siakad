package com.roysitumorang.siakad.models;

import java.time.LocalDate;
import java.util.UUID;

/** What everyone may know about an employee who teaches. {@code id} is the employee's. */
public record Lecturer(
        UUID id,
        String fullName,
        UUID studyProgramId,
        String studyProgramName,
        String nuptk,
        String nidn,
        Type lecturerType,
        Rank academicRank,
        HighestDegree highestDegree,
        String certificateNumber,
        LocalDate leftOn) {

    /** Dosen tetap and dosen tidak tetap. */
    public enum Type implements TextValue { PERMANENT, NON_PERMANENT }

    /** Jabatan akademik, by its Indonesian name, because translations differ. */
    public enum Rank implements TextValue { NONE, ASISTEN_AHLI, LEKTOR, LEKTOR_KEPALA, PROFESOR }

    public enum HighestDegree implements TextValue { S2, S3, SPECIALIST }

    public record Input(
            UUID studyProgramId,
            String nuptk,
            String nidn,
            Type lecturerType,
            Rank academicRank,
            HighestDegree highestDegree,
            String certificateNumber) {
    }

    public record Filter(String keyword, UUID studyProgramId) {
    }
}
