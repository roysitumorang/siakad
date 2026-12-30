package com.roysitumorang.siakad.models;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.UUID;

/** An account that can sign in. */
public record User(
        UUID id,
        String username,
        String fullName,
        Role role,
        UUID employeeId,
        UUID studentId,
        @JsonIgnore String passwordHash,
        Instant lockedUntil,
        Instant createdAt,
        Instant updatedAt) {

    /** What an admin fills in; the password only when the account is made. */
    public record Input(String username, String fullName, Role role, UUID employeeId, UUID studentId, String password) {
    }

    public record Filter(String keyword, Role role) {
    }

    public record SignedIn(String idToken, Instant expiredAt, User user) {
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }
}
