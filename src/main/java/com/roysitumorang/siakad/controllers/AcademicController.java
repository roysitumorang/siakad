package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.Faculty;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.Room;
import com.roysitumorang.siakad.models.StudyProgram;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.AcademicSanitizer;
import com.roysitumorang.siakad.services.AcademicService;

/** Faculties, study programs, rooms and semesters: read by everyone signed in, changed by the academic office. */
public final class AcademicController implements Controller {
    private static final Access STAFF = Access.only(Role.ACADEMIC);

    private final AcademicService academicService;

    public AcademicController(AcademicService academicService) {
        this.academicService = academicService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/faculties", Access.SIGNED_IN, this::indexFaculties)
                .post("/v1/faculties", STAFF, this::createFaculty)
                .put("/v1/faculties/{id}", STAFF, this::updateFaculty)
                .delete("/v1/faculties/{id}", STAFF, this::deleteFaculty)
                .get("/v1/study_programs", Access.SIGNED_IN, this::indexPrograms)
                .post("/v1/study_programs", STAFF, this::createProgram)
                .get("/v1/study_programs/{id}", Access.SIGNED_IN, this::showProgram)
                .put("/v1/study_programs/{id}", STAFF, this::updateProgram)
                .delete("/v1/study_programs/{id}", STAFF, this::deleteProgram)
                .get("/v1/rooms", Access.SIGNED_IN, this::indexRooms)
                .post("/v1/rooms", STAFF, this::createRoom)
                .put("/v1/rooms/{id}", STAFF, this::updateRoom)
                .delete("/v1/rooms/{id}", STAFF, this::deleteRoom)
                .get("/v1/academic_periods", Access.SIGNED_IN, this::indexPeriods)
                .post("/v1/academic_periods", STAFF, this::createPeriod)
                .get("/v1/academic_periods/current", Access.SIGNED_IN, this::showCurrentPeriod)
                .get("/v1/academic_periods/{id}", Access.SIGNED_IN, this::showPeriod)
                .put("/v1/academic_periods/{id}", STAFF, this::updatePeriod)
                .post("/v1/academic_periods/{id}/close", STAFF, this::closePeriod);
    }

    private Response indexFaculties(Request request) {
        return Response.ok(academicService.findFaculties(request.query("q"), request.page()));
    }

    private Response createFaculty(Request request) {
        Faculty.Input input = AcademicSanitizer.faculty(request.body());
        return Response.created("faculty created", academicService.createFaculty(input, request.currentUser().id()));
    }

    private Response updateFaculty(Request request) {
        Faculty.Input input = AcademicSanitizer.faculty(request.body());
        return Response.ok(
                "faculty updated",
                academicService.updateFaculty(request.pathId("faculty"), input, request.currentUser().id()));
    }

    private Response deleteFaculty(Request request) {
        academicService.deleteFaculty(request.pathId("faculty"), request.currentUser().id());
        return Response.noContent();
    }

    private Response indexPrograms(Request request) {
        StudyProgram.Filter filter = new StudyProgram.Filter(request.query("q"), request.queryUuid("faculty_id"));
        return Response.ok(academicService.findPrograms(filter, request.page()));
    }

    private Response createProgram(Request request) {
        StudyProgram.Input input = AcademicSanitizer.studyProgram(request.body());
        return Response.created(
                "study program created", academicService.createProgram(input, request.currentUser().id()));
    }

    private Response showProgram(Request request) {
        return Response.ok(academicService.findProgram(request.pathId("study program")));
    }

    private Response updateProgram(Request request) {
        StudyProgram.Input input = AcademicSanitizer.studyProgram(request.body());
        return Response.ok(
                "study program updated",
                academicService.updateProgram(request.pathId("study program"), input, request.currentUser().id()));
    }

    private Response deleteProgram(Request request) {
        academicService.deleteProgram(request.pathId("study program"), request.currentUser().id());
        return Response.noContent();
    }

    private Response indexRooms(Request request) {
        return Response.ok(academicService.findRooms(request.query("q"), request.page()));
    }

    private Response createRoom(Request request) {
        Room.Input input = AcademicSanitizer.room(request.body());
        return Response.created("room created", academicService.createRoom(input, request.currentUser().id()));
    }

    private Response updateRoom(Request request) {
        Room.Input input = AcademicSanitizer.room(request.body());
        return Response.ok(
                "room updated", academicService.updateRoom(request.pathId("room"), input, request.currentUser().id()));
    }

    private Response deleteRoom(Request request) {
        academicService.deleteRoom(request.pathId("room"), request.currentUser().id());
        return Response.noContent();
    }

    private Response indexPeriods(Request request) {
        return Response.ok(academicService.findPeriods(request.page()));
    }

    private Response showCurrentPeriod(Request request) {
        return Response.ok(academicService.findCurrentPeriod());
    }

    private Response showPeriod(Request request) {
        return Response.ok(academicService.findPeriod(request.pathId("semester")));
    }

    private Response createPeriod(Request request) {
        AcademicPeriod.Input input = AcademicSanitizer.period(request.body());
        return Response.created("semester created", academicService.createPeriod(input, request.currentUser().id()));
    }

    private Response updatePeriod(Request request) {
        AcademicPeriod.Input input = AcademicSanitizer.period(request.body());
        return Response.ok(
                "semester updated",
                academicService.updatePeriod(request.pathId("semester"), input, request.currentUser().id()));
    }

    private Response closePeriod(Request request) {
        return Response.ok(
                "semester closed", academicService.closePeriod(request.pathId("semester"), request.currentUser().id()));
    }
}
