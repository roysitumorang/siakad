package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Graduation;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.StudyPlanSanitizer;
import com.roysitumorang.siakad.services.GraduationService;

/** Graduations: asked for by students, decided by the academic office. */
public final class GraduationController implements Controller {
    private static final Access STAFF = Access.only(Role.ACADEMIC);
    private static final Access STUDENT = Access.only(Role.STUDENT);

    private final GraduationService graduationService;

    public GraduationController(GraduationService graduationService) {
        this.graduationService = graduationService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/graduations", STAFF, this::index)
                .post("/v1/graduations", STUDENT, this::request)
                .get("/v1/graduations/mine", STUDENT, this::indexMine)
                .get("/v1/graduations/eligibility", STUDENT, this::showEligibility)
                .post("/v1/graduations/{id}/approve", STAFF, this::approve)
                .post("/v1/graduations/{id}/reject", STAFF, this::reject);
    }

    private Response index(Request request) {
        Graduation.Filter filter = new Graduation.Filter(
                request.queryChoice("status", Graduation.Status.class), request.queryUuid("student_id"));
        return Response.ok(graduationService.findGraduations(filter, request.page()));
    }

    private Response indexMine(Request request) {
        Graduation.Filter filter = new Graduation.Filter(null, request.currentUser().requireStudentId());
        return Response.ok(graduationService.findGraduations(filter, request.page()));
    }

    private Response showEligibility(Request request) {
        return Response.ok(graduationService.findEligibility(request.currentUser().requireStudentId()));
    }

    private Response request(Request request) {
        String thesisTitle = StudyPlanSanitizer.thesisTitle(request.body());
        return Response.created("graduation requested", graduationService.request(
                request.currentUser().requireStudentId(), thesisTitle, request.currentUser().id()));
    }

    private Response approve(Request request) {
        Graduation.Approval approval = StudyPlanSanitizer.approval(request.body());
        return Response.ok(
                "graduation approved",
                graduationService.approve(request.pathId("graduation"), approval, request.currentUser().id()));
    }

    private Response reject(Request request) {
        String note = StudyPlanSanitizer.note(request.body());
        return Response.ok(
                "graduation rejected",
                graduationService.reject(request.pathId("graduation"), note, request.currentUser().id()));
    }
}
