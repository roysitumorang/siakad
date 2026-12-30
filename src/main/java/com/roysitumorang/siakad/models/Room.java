package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.util.UUID;

public record Room(UUID id, String code, String building, int capacity, Instant createdAt, Instant updatedAt) {
    public record Input(String code, String building, int capacity) {
    }
}
