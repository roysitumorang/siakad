package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** A class of a course in a semester. Called CourseClass because Class is taken by Java. */
public record CourseClass(
        UUID id,
        UUID periodId,
        String periodCode,
        UUID courseId,
        String courseCode,
        String courseName,
        int credits,
        String name,
        int capacity,
        int enrolledCount,
        List<Teacher> lecturers,
        List<Meeting> meetings,
        Instant gradedAt,
        Instant createdAt,
        Instant updatedAt) {

    public record Teacher(UUID id, String fullName) {
    }

    /** Every week at the same time. {@code weekday} is 1 for Monday; {@code roomId} is null online. */
    public record Meeting(UUID roomId, String roomCode, int weekday, LocalTime startsAt, LocalTime endsAt) {
        /** The same time and place; the code of the room is only for reading. */
        boolean isSameAs(MeetingInput other) {
            return Objects.equals(roomId, other.roomId()) && weekday == other.weekday()
                    && startsAt.equals(other.startsAt()) && endsAt.equals(other.endsAt());
        }
    }

    public record MeetingInput(UUID roomId, int weekday, LocalTime startsAt, LocalTime endsAt) {
    }

    /** @param lecturerIds the coordinator first */
    public record Input(
            UUID periodId,
            UUID courseId,
            String name,
            int capacity,
            List<UUID> lecturerIds,
            List<MeetingInput> meetings) {
    }

    public record Filter(UUID periodId, UUID courseId, UUID lecturerId) {
    }

    public boolean isTaughtBy(UUID employeeId) {
        return lecturers.stream().anyMatch(lecturer -> lecturer.id().equals(employeeId));
    }

    /** CLS-05: whether the timetable is the one of {@code input}, in any order. */
    public boolean hasMeetings(List<MeetingInput> input) {
        return input.size() == meetings.size()
                && input.stream().allMatch(item -> meetings.stream().anyMatch(meeting -> meeting.isSameAs(item)));
    }
}
