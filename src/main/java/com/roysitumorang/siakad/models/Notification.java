package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.util.UUID;

/** A message for everyone with a role. {@code recordId} is what it is about; {@code kind} says which table. */
public record Notification(
        UUID id,
        Role role,
        Kind kind,
        String title,
        String body,
        UUID recordId,
        Instant createdAt,
        UUID readBy,
        Instant readAt) {

    public enum Kind implements TextValue {
        CONTRACT_ENDING,
        ACCREDITATION_EXPIRING,
        GRADES_LATE
    }

    /** @param occasion the due date or number it warns about: the same warning is written once */
    public record Input(Role role, Kind kind, String title, String body, UUID recordId, String occasion) {
    }
}
