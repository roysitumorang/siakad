package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.StudyPlan;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.StudyPlanSanitizer;
import com.roysitumorang.siakad.services.StudyPlanService;
import java.util.UUID;

/** Study plans (KRS): made by students, approved by their advisors. */
public final class StudyPlanController implements Controller {
    private static final Access EVERYONE = Access.only(Role.ACADEMIC, Role.LECTURER, Role.STUDENT);
    private static final Access AUTHORS = Access.only(Role.ACADEMIC, Role.STUDENT);
    private static final Access ADVISORS = Access.only(Role.ACADEMIC, Role.LECTURER);

    private final StudyPlanService studyPlanService;

    public StudyPlanController(StudyPlanService studyPlanService) {
        this.studyPlanService = studyPlanService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/study_plans", EVERYONE, this::index)
                .post("/v1/study_plans", AUTHORS, this::create)
                .get("/v1/study_plans/{id}", EVERYONE, this::show)
                .post("/v1/study_plans/{id}/classes", AUTHORS, this::addClass)
                .delete("/v1/enrollments/{id}", AUTHORS, this::removeClass)
                .post("/v1/study_plans/{id}/submit", AUTHORS, this::submit)
                .post("/v1/study_plans/{id}/approve", ADVISORS, this::approve)
                .post("/v1/study_plans/{id}/send_back", ADVISORS, this::sendBack);
    }

    private Response index(Request request) {
        StudyPlan.Filter filter = new StudyPlan.Filter(
                request.queryUuid("period_id"),
                request.queryChoice("status", StudyPlan.Status.class),
                request.queryUuid("advisor_id"),
                request.queryUuid("student_id"));
        return Response.ok(studyPlanService.findPlans(filter, request.currentUser(), request.page()));
    }

    private Response create(Request request) {
        StudyPlanSanitizer.NewPlan plan = StudyPlanSanitizer.newPlan(request.body());
        return Response.created(
                "study plan created",
                studyPlanService.create(plan.periodId(), plan.studentId(), request.currentUser()));
    }

    private Response show(Request request) {
        return Response.ok(studyPlanService.findPlanFor(request.pathId("study plan"), request.currentUser()));
    }

    private Response addClass(Request request) {
        UUID classId = StudyPlanSanitizer.classId(request.body());
        return Response.created(
                "class added",
                studyPlanService.addClass(request.pathId("study plan"), classId, request.currentUser()));
    }

    private Response removeClass(Request request) {
        return Response.ok(
                "class removed",
                studyPlanService.removeClass(request.pathId("class in a study plan"), request.currentUser()));
    }

    private Response submit(Request request) {
        return Response.ok(
                "study plan submitted", studyPlanService.submit(request.pathId("study plan"), request.currentUser()));
    }

    private Response approve(Request request) {
        return Response.ok(
                "study plan approved", studyPlanService.approve(request.pathId("study plan"), request.currentUser()));
    }

    private Response sendBack(Request request) {
        String note = StudyPlanSanitizer.note(request.body());
        return Response.ok(
                "study plan sent back",
                studyPlanService.sendBack(request.pathId("study plan"), note, request.currentUser()));
    }
}
