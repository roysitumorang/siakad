package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** {@code studyProgramId} is null for a course of the whole university. */
public record Course(
        UUID id,
        UUID studyProgramId,
        String code,
        String name,
        int theoryCredits,
        int practiceCredits,
        int credits,
        List<UUID> prerequisiteIds,
        Instant createdAt,
        Instant updatedAt) {

    public record Input(
            UUID studyProgramId,
            String code,
            String name,
            int theoryCredits,
            int practiceCredits,
            List<UUID> prerequisiteIds) {
    }

    public record Filter(String keyword, UUID studyProgramId) {
    }
}
