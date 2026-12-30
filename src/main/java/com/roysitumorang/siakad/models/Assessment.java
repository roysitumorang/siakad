package com.roysitumorang.siakad.models;

import java.math.BigDecimal;
import java.util.UUID;

/** One part of the final score of a class. */
public record Assessment(UUID id, UUID classId, String name, Kind kind, int weight) {
    /** Tugas and everything else during the semester, UTS, and UAS. */
    public enum Kind implements TextValue { COURSEWORK, MIDTERM_EXAM, FINAL_EXAM }

    public record Input(String name, Kind kind, int weight) {
    }

    public record ScoreInput(UUID enrollmentId, BigDecimal score) {
    }
}
