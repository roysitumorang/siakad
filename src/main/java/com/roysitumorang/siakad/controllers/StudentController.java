package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.Student;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.StudentSanitizer;
import com.roysitumorang.siakad.services.ResultService;
import com.roysitumorang.siakad.services.StudentService;
import java.util.UUID;

/** Students, their semesters and results. */
public final class StudentController implements Controller {
    private static final Access STAFF = Access.only(Role.ACADEMIC);
    private static final Access READERS = Access.only(Role.ACADEMIC, Role.FINANCE, Role.LECTURER);
    private static final Access RESULT_READERS = Access.only(Role.ACADEMIC, Role.LECTURER);
    private static final Access STUDENT = Access.only(Role.STUDENT);

    private final StudentService studentService;
    private final ResultService resultService;

    public StudentController(StudentService studentService, ResultService resultService) {
        this.studentService = studentService;
        this.resultService = resultService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/students", READERS, this::index)
                .post("/v1/students", STAFF, this::create)
                .get("/v1/students/me", STUDENT, this::showMe)
                .put("/v1/students/me/contact", STUDENT, this::updateMyContact)
                .get("/v1/students/me/semesters", STUDENT, this::indexMySemesters)
                .get("/v1/students/me/results", STUDENT, this::showMyResults)
                .get("/v1/students/me/transcript", STUDENT, this::showMyTranscript)
                .get("/v1/students/{id}", READERS, this::show)
                .put("/v1/students/{id}", STAFF, this::update)
                .post("/v1/students/{id}/leave", STAFF, this::leave)
                .get("/v1/students/{id}/semesters", RESULT_READERS, this::indexSemesters)
                .post("/v1/students/{id}/semester_leaves", STAFF, this::takeSemesterLeave)
                .get("/v1/students/{id}/results", RESULT_READERS, this::showResults)
                .get("/v1/students/{id}/transcript", RESULT_READERS, this::showTranscript);
    }

    private Response index(Request request) {
        Student.Filter filter = new Student.Filter(
                request.query("q"),
                request.queryUuid("study_program_id"),
                request.queryChoice("status", Student.Status.class),
                request.queryUuid("advisor_id"));
        return Response.ok(studentService.findStudents(filter, request.currentUser(), request.page()));
    }

    private Response create(Request request) {
        Student.Input input = StudentSanitizer.newStudent(request.body());
        return Response.created("student created", studentService.create(input, request.currentUser().id()));
    }

    private Response showMe(Request request) {
        return Response.ok(studentService.findStudent(request.currentUser().requireStudentId()));
    }

    private Response updateMyContact(Request request) {
        Student.Contact contact = StudentSanitizer.contact(request.body());
        return Response.ok("contact updated", studentService.updateContact(
                request.currentUser().requireStudentId(), contact, request.currentUser().id()));
    }

    private Response indexMySemesters(Request request) {
        return Response.ok(studentService.findSemesters(request.currentUser().requireStudentId()));
    }

    private Response showMyResults(Request request) {
        UUID periodId = request.required("period_id", request.queryUuid("period_id"));
        return Response.ok(resultService.findSemesterResult(request.currentUser().requireStudentId(), periodId));
    }

    private Response showMyTranscript(Request request) {
        return Response.ok(resultService.findTranscript(request.currentUser().requireStudentId()));
    }

    private Response show(Request request) {
        return Response.ok(studentService.findStudentFor(request.pathId("student"), request.currentUser()));
    }

    private Response update(Request request) {
        Student.Input input = StudentSanitizer.existingStudent(request.body());
        return Response.ok(
                "student updated", studentService.update(request.pathId("student"), input, request.currentUser().id()));
    }

    private Response leave(Request request) {
        Student.Leaving leaving = StudentSanitizer.leaving(request.body());
        return Response.ok(
                "student updated", studentService.leave(request.pathId("student"), leaving, request.currentUser().id()));
    }

    private Response indexSemesters(Request request) {
        return Response.ok(studentService.findSemesters(findReadable(request).id()));
    }

    private Response takeSemesterLeave(Request request) {
        StudentSanitizer.SemesterLeave leave = StudentSanitizer.semesterLeave(request.body());
        return Response.created("semester leave created", studentService.takeSemesterLeave(
                request.pathId("student"), leave.periodId(), leave.reason(), request.currentUser().id()));
    }

    private Response showResults(Request request) {
        UUID periodId = request.required("period_id", request.queryUuid("period_id"));
        return Response.ok(resultService.findSemesterResult(findReadable(request).id(), periodId));
    }

    private Response showTranscript(Request request) {
        return Response.ok(resultService.findTranscript(findReadable(request).id()));
    }

    /** STU-05 */
    private Student findReadable(Request request) {
        return studentService.findStudentFor(request.pathId("student"), request.currentUser());
    }
}
