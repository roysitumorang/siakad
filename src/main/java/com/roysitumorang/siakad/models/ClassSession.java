package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A meeting that took place: who taught what on which day. */
public record ClassSession(
        UUID id,
        UUID classId,
        int number,
        LocalDate heldOn,
        UUID lecturerId,
        String lecturerName,
        String topic,
        int presentCount,
        Instant createdAt,
        Instant updatedAt) {

    /** Hadir, sakit, izin, alpa. Only an absence counts against the student. */
    public enum Presence implements TextValue { PRESENT, SICK, EXCUSED, ABSENT }

    public record PresenceInput(UUID enrollmentId, Presence status) {
    }

    public record PresenceRow(UUID enrollmentId, String studentNumber, String studentName, Presence status) {
    }

    /** @param lecturerId null for the lecturer who sends it */
    public record Input(int number, LocalDate heldOn, UUID lecturerId, String topic, List<PresenceInput> attendances) {
    }
}
