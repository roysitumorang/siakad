package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A semester. {@code code} is the one PDDikti uses: 20271 for the odd semester of 2027/2028. */
public record AcademicPeriod(
        UUID id,
        int year,
        Term term,
        String code,
        LocalDate startsOn,
        LocalDate endsOn,
        LocalDate planStartsOn,
        LocalDate planEndsOn,
        LocalDate gradingEndsOn,
        Instant closedAt,
        Instant createdAt,
        Instant updatedAt) {

    /** Ganjil, genap and antara (pendek). */
    public enum Term implements TextValue { ODD, EVEN, SHORT }

    public record Input(
            int year,
            Term term,
            LocalDate startsOn,
            LocalDate endsOn,
            LocalDate planStartsOn,
            LocalDate planEndsOn,
            LocalDate gradingEndsOn) {
    }

    /** KRS-01: whether students may change their study plans on {@code date}. */
    public boolean isPlanOpenOn(LocalDate date) {
        return closedAt == null && !date.isBefore(planStartsOn) && !date.isAfter(planEndsOn);
    }

    public boolean contains(LocalDate date) {
        return !date.isBefore(startsOn) && !date.isAfter(endsOn);
    }
}
