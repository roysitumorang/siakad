package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Course;
import com.roysitumorang.siakad.models.Curriculum;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.AcademicSanitizer;
import com.roysitumorang.siakad.services.CourseService;

/** Courses and curricula: read by everyone signed in, changed by the academic office. */
public final class CourseController implements Controller {
    private static final Access STAFF = Access.only(Role.ACADEMIC);

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/courses", Access.SIGNED_IN, this::index)
                .post("/v1/courses", STAFF, this::create)
                .get("/v1/courses/{id}", Access.SIGNED_IN, this::show)
                .put("/v1/courses/{id}", STAFF, this::update)
                .delete("/v1/courses/{id}", STAFF, this::delete)
                .get("/v1/curricula", Access.SIGNED_IN, this::indexCurricula)
                .post("/v1/curricula", STAFF, this::createCurriculum)
                .get("/v1/curricula/{id}", Access.SIGNED_IN, this::showCurriculum)
                .put("/v1/curricula/{id}", STAFF, this::updateCurriculum)
                .delete("/v1/curricula/{id}", STAFF, this::deleteCurriculum);
    }

    private Response index(Request request) {
        Course.Filter filter = new Course.Filter(request.query("q"), request.queryUuid("study_program_id"));
        return Response.ok(courseService.findCourses(filter, request.page()));
    }

    private Response create(Request request) {
        Course.Input input = AcademicSanitizer.course(request.body());
        return Response.created("course created", courseService.create(input, request.currentUser().id()));
    }

    private Response show(Request request) {
        return Response.ok(courseService.findCourse(request.pathId("course")));
    }

    private Response update(Request request) {
        Course.Input input = AcademicSanitizer.course(request.body());
        return Response.ok(
                "course updated", courseService.update(request.pathId("course"), input, request.currentUser().id()));
    }

    private Response delete(Request request) {
        courseService.delete(request.pathId("course"), request.currentUser().id());
        return Response.noContent();
    }

    private Response indexCurricula(Request request) {
        return Response.ok(courseService.findCurricula(request.queryUuid("study_program_id"), request.page()));
    }

    private Response createCurriculum(Request request) {
        Curriculum.Input input = AcademicSanitizer.curriculum(request.body());
        return Response.created(
                "curriculum created", courseService.createCurriculum(input, request.currentUser().id()));
    }

    private Response showCurriculum(Request request) {
        return Response.ok(courseService.findCurriculum(request.pathId("curriculum")));
    }

    private Response updateCurriculum(Request request) {
        Curriculum.Input input = AcademicSanitizer.curriculum(request.body());
        return Response.ok(
                "curriculum updated",
                courseService.updateCurriculum(request.pathId("curriculum"), input, request.currentUser().id()));
    }

    private Response deleteCurriculum(Request request) {
        courseService.deleteCurriculum(request.pathId("curriculum"), request.currentUser().id());
        return Response.noContent();
    }
}
