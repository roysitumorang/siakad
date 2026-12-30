package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.util.UUID;

public record Position(UUID id, String name, JobType jobType, Instant createdAt, Instant updatedAt) {
    /** What people in the position do: only a lecturer teaches. */
    public enum JobType implements TextValue { LECTURER, STAFF }

    public record Input(String name, JobType jobType) {
    }
}
