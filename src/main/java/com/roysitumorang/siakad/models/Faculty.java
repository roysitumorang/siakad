package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.util.UUID;

public record Faculty(
        UUID id, String code, String name, UUID deanId, String deanName, Instant createdAt, Instant updatedAt) {

    public record Input(String code, String name, UUID deanId) {
    }
}
