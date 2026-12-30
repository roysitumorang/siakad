package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.models.Graduation;
import com.roysitumorang.siakad.router.RequestBody;
import java.util.UUID;

/** Reads the bodies of the study plan and graduation routes. */
public final class StudyPlanSanitizer {
    private StudyPlanSanitizer() {
    }

    /** @param studentId for the academic office; a student's own plan needs none */
    public record NewPlan(UUID periodId, UUID studentId) {
    }

    public static NewPlan newPlan(RequestBody body) {
        NewPlan plan = new NewPlan(body.uuid("period_id"), body.optionalUuid("student_id"));
        body.finish();
        return plan;
    }

    public static UUID classId(RequestBody body) {
        UUID id = body.uuid("class_id");
        body.finish();
        return id;
    }

    public static String note(RequestBody body) {
        String note = body.text("note", 500);
        body.finish();
        return note;
    }

    public static String thesisTitle(RequestBody body) {
        String title = body.text("thesis_title", 500);
        body.finish();
        return title;
    }

    public static Graduation.Approval approval(RequestBody body) {
        Graduation.Approval approval =
                new Graduation.Approval(body.text("diploma_number", 100), body.date("graduated_on"));
        body.finish();
        return approval;
    }
}
