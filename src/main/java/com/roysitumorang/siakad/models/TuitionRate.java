package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.util.UUID;

/** What a semester costs (UKT) for one group of the students who entered the program in a year. */
public record TuitionRate(
        UUID id, UUID studyProgramId, int entryYear, int tuitionGroup, long amount, Instant createdAt, Instant updatedAt) {

    public record Input(UUID studyProgramId, int entryYear, int tuitionGroup, long amount) {
    }

    public record Filter(UUID studyProgramId, Integer entryYear) {
    }
}
