package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The courses of a program for the students who start under it. {@code courses} is null in a list. */
public record Curriculum(
        UUID id,
        UUID studyProgramId,
        String name,
        int startYear,
        List<Item> courses,
        Instant createdAt,
        Instant updatedAt) {

    /** @param semester the semester in which the course is planned; a student may take it in another one */
    public record Item(UUID courseId, String code, String name, int credits, int semester, boolean isRequired) {
    }

    public record ItemInput(UUID courseId, int semester, boolean isRequired) {
    }

    public record Input(UUID studyProgramId, String name, int startYear, List<ItemInput> courses) {
    }

    public Curriculum withCourses(List<Item> items) {
        return new Curriculum(id, studyProgramId, name, startYear, items, createdAt, updatedAt);
    }
}
