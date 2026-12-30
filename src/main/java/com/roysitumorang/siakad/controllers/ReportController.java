package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.services.ReportService;
import java.util.UUID;

/** Reports for the management and the offices they are about. */
public final class ReportController implements Controller {
    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/reports/students", Access.only(Role.ACADEMIC, Role.FINANCE), this::students)
                .get("/v1/reports/tuition", Access.only(Role.FINANCE), this::tuition)
                .get("/v1/reports/teaching_loads", Access.only(Role.ACADEMIC, Role.HR), this::teachingLoads)
                .get("/v1/reports/grades", Access.only(Role.ACADEMIC), this::grades);
    }

    private Response students(Request request) {
        return Response.ok(reportService.countStudents());
    }

    private Response tuition(Request request) {
        return Response.ok(reportService.sumTuition(period(request)));
    }

    private Response teachingLoads(Request request) {
        return Response.ok(reportService.sumTeachingLoads(period(request)));
    }

    private Response grades(Request request) {
        return Response.ok(reportService.countGrades(period(request), request.queryUuid("course_id")));
    }

    private static UUID period(Request request) {
        return request.required("period_id", request.queryUuid("period_id"));
    }
}
