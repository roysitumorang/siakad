package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Assessment;
import com.roysitumorang.siakad.models.ClassSession;
import com.roysitumorang.siakad.models.CourseClass;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.ClassSanitizer;
import com.roysitumorang.siakad.services.ClassService;
import com.roysitumorang.siakad.services.GradeService;
import java.util.List;

/** Classes and their timetable, and for lecturers the sessions, scores and grades of their own classes. */
public final class ClassController implements Controller {
    private static final Access STAFF = Access.only(Role.ACADEMIC);
    private static final Access TEACHERS = Access.only(Role.ACADEMIC, Role.LECTURER);

    private final ClassService classService;
    private final GradeService gradeService;

    public ClassController(ClassService classService, GradeService gradeService) {
        this.classService = classService;
        this.gradeService = gradeService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/classes", Access.SIGNED_IN, this::index)
                .post("/v1/classes", STAFF, this::create)
                .get("/v1/classes/{id}", Access.SIGNED_IN, this::show)
                .put("/v1/classes/{id}", STAFF, this::update)
                .delete("/v1/classes/{id}", STAFF, this::delete)
                .get("/v1/classes/{id}/sessions", TEACHERS, this::indexSessions)
                .post("/v1/classes/{id}/sessions", TEACHERS, this::createSession)
                .delete("/v1/class_sessions/{id}", STAFF, this::deleteSession)
                .get("/v1/class_sessions/{id}/attendances", TEACHERS, this::indexPresences)
                .put("/v1/class_sessions/{id}/attendances", TEACHERS, this::updatePresences)
                .put("/v1/classes/{id}/assessments", TEACHERS, this::replaceAssessments)
                .put("/v1/assessments/{id}/scores", TEACHERS, this::saveScores)
                .get("/v1/classes/{id}/gradebook", TEACHERS, this::showGradebook)
                .post("/v1/classes/{id}/publish_grades", TEACHERS, this::publish)
                .put("/v1/enrollments/{id}/grade", STAFF, this::correct);
    }

    private Response index(Request request) {
        CourseClass.Filter filter = new CourseClass.Filter(
                request.queryUuid("period_id"), request.queryUuid("course_id"), request.queryUuid("lecturer_id"));
        return Response.ok(classService.findClasses(filter, request.page()));
    }

    private Response create(Request request) {
        CourseClass.Input input = ClassSanitizer.courseClass(request.body());
        return Response.created("class created", classService.create(input, request.currentUser().id()));
    }

    private Response show(Request request) {
        return Response.ok(classService.findClass(request.pathId("class")));
    }

    private Response update(Request request) {
        CourseClass.Input input = ClassSanitizer.courseClass(request.body());
        return Response.ok(
                "class updated", classService.update(request.pathId("class"), input, request.currentUser().id()));
    }

    private Response delete(Request request) {
        classService.delete(request.pathId("class"));
        return Response.noContent();
    }

    private Response indexSessions(Request request) {
        return Response.ok(classService.findSessions(request.pathId("class"), request.currentUser()));
    }

    private Response createSession(Request request) {
        ClassSession.Input input = ClassSanitizer.session(request.body());
        return Response.created(
                "session created", classService.createSession(request.pathId("class"), input, request.currentUser()));
    }

    private Response deleteSession(Request request) {
        classService.deleteSession(request.pathId("class session"));
        return Response.noContent();
    }

    private Response indexPresences(Request request) {
        return Response.ok(classService.findPresences(request.pathId("class session"), request.currentUser()));
    }

    private Response updatePresences(Request request) {
        List<ClassSession.PresenceInput> presences = ClassSanitizer.presences(request.body());
        return Response.ok(
                "attendances saved",
                classService.updatePresences(request.pathId("class session"), presences, request.currentUser()));
    }

    private Response replaceAssessments(Request request) {
        List<Assessment.Input> assessments = ClassSanitizer.assessments(request.body());
        return Response.ok(
                "assessments saved",
                gradeService.replaceAssessments(request.pathId("class"), assessments, request.currentUser()));
    }

    private Response saveScores(Request request) {
        List<Assessment.ScoreInput> scores = ClassSanitizer.scores(request.body());
        return Response.ok(
                "scores saved", gradeService.saveScores(request.pathId("assessment"), scores, request.currentUser()));
    }

    private Response showGradebook(Request request) {
        return Response.ok(gradeService.findGradebook(request.pathId("class"), request.currentUser()));
    }

    private Response publish(Request request) {
        return Response.ok("grades published", gradeService.publish(request.pathId("class"), request.currentUser()));
    }

    private Response correct(Request request) {
        ClassSanitizer.Correction correction = ClassSanitizer.correction(request.body());
        return Response.ok("grade corrected", gradeService.correct(
                request.pathId("grade"), correction.score(), correction.reason(), request.currentUser().id()));
    }
}
