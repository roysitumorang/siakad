package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.models.Assessment;
import com.roysitumorang.siakad.models.ClassSession;
import com.roysitumorang.siakad.models.CourseClass;
import com.roysitumorang.siakad.router.RequestBody;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Reads the bodies of the class, session, assessment and grade routes. */
public final class ClassSanitizer {
    private static final int MAXIMUM_STUDENTS = 1_000;

    private ClassSanitizer() {
    }

    public record Correction(BigDecimal score, String reason) {
    }

    public static CourseClass.Input courseClass(RequestBody body) {
        UUID periodId = body.uuid("period_id");
        UUID courseId = body.uuid("course_id");
        String name = body.text("name", 20);
        int capacity = body.integer("capacity", 1, MAXIMUM_STUDENTS);
        List<UUID> lecturerIds = body.uuids("lecturer_ids", 1, 10);
        List<CourseClass.MeetingInput> meetings = new ArrayList<>();
        for (RequestBody item : body.children("meetings", 1, 7)) {
            CourseClass.MeetingInput meeting = new CourseClass.MeetingInput(
                    item.optionalUuid("room_id"),
                    item.integer("weekday", 1, 7),
                    item.timeOfDay("starts_at"),
                    item.timeOfDay("ends_at"));
            item.require(
                    meeting.startsAt() == null || meeting.endsAt() == null
                            || meeting.startsAt().isBefore(meeting.endsAt()),
                    "ends_at",
                    "must be after starts_at");
            meetings.add(meeting);
        }
        body.finish();
        return new CourseClass.Input(periodId, courseId, name, capacity, lecturerIds, meetings);
    }

    public static ClassSession.Input session(RequestBody body) {
        ClassSession.Input input = new ClassSession.Input(
                body.integer("number", 1, 64),
                body.date("held_on"),
                body.optionalUuid("lecturer_id"),
                body.text("topic", 500),
                readPresences(body, 0));
        body.finish();
        return input;
    }

    public static List<ClassSession.PresenceInput> presences(RequestBody body) {
        List<ClassSession.PresenceInput> presences = readPresences(body, 1);
        body.finish();
        return presences;
    }

    private static List<ClassSession.PresenceInput> readPresences(RequestBody body, int minimum) {
        List<ClassSession.PresenceInput> presences = new ArrayList<>();
        for (RequestBody item : body.children("attendances", minimum, MAXIMUM_STUDENTS)) {
            presences.add(new ClassSession.PresenceInput(
                    item.uuid("enrollment_id"), item.choice("status", ClassSession.Presence.class)));
        }
        requireDifferent(body, "attendances", presences.stream().map(ClassSession.PresenceInput::enrollmentId).toList());
        return presences;
    }

    public static List<Assessment.Input> assessments(RequestBody body) {
        List<Assessment.Input> assessments = new ArrayList<>();
        for (RequestBody item : body.children("assessments", 1, 20)) {
            assessments.add(new Assessment.Input(
                    item.text("name", 50), item.choice("kind", Assessment.Kind.class), item.integer("weight", 1, 100)));
        }
        body.finish();
        // GRD-01
        int total = assessments.stream().mapToInt(Assessment.Input::weight).sum();
        body.require(total == 100, "assessments", "must weigh 100 together, not " + total);
        body.finish();
        return assessments;
    }

    public static List<Assessment.ScoreInput> scores(RequestBody body) {
        List<Assessment.ScoreInput> scores = new ArrayList<>();
        for (RequestBody item : body.children("scores", 1, MAXIMUM_STUDENTS)) {
            scores.add(new Assessment.ScoreInput(item.uuid("enrollment_id"), item.decimal("score", 0, 100)));
        }
        requireDifferent(body, "scores", scores.stream().map(Assessment.ScoreInput::enrollmentId).toList());
        body.finish();
        return scores;
    }

    public static Correction correction(RequestBody body) {
        Correction correction = new Correction(body.decimal("score", 0, 100), body.text("reason", 500));
        body.finish();
        return correction;
    }

    private static void requireDifferent(RequestBody body, String name, List<UUID> enrollmentIds) {
        body.require(
                enrollmentIds.stream().distinct().count() == enrollmentIds.size(), name, "must name each student once");
    }
}
