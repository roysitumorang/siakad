package com.roysitumorang.siakad.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.roysitumorang.siakad.models.Role;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** docs/specs/10-study-plans.md, through the API. */
class StudyPlanApiTest extends CampusApiTest {
    @Test
    @DisplayName("KRS-01: after paying, on the days of the plan; the academic office helps who is late")
    void window() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        post(student.token(), "/v1/study_plans", body("period_id", campus.odd())).expect(422, "tuition must be paid first");
        register(student, campus.odd());
        travelTo(LocalDate.of(campus.year(), 9, 1));
        post(student.token(), "/v1/study_plans", body("period_id", campus.odd())).expect(422, "study plans are open from");
        String academic = signInAs(Role.ACADEMIC, null);
        post(academic, "/v1/study_plans", body("period_id", campus.odd())).expect(400, "student_id: is required");
        String plan = post(academic, "/v1/study_plans", body("period_id", campus.odd(), "student_id", student.id()))
                .expect(201).id();
        String classId = createClass(campus.odd(), course, campus.lecturer(), 10, 2, 8);
        choose(student, plan, classId).expect(422, "study plans are open from");
        post(academic, "/v1/study_plans/" + plan + "/classes", body("class_id", classId)).expect(201);
        post(student.token(), "/v1/study_plans", body("period_id", campus.odd())).expect(422);
    }

    @Test
    @DisplayName("KRS-02, KRS-04, KRS-06: the credits, the timetable and the curriculum")
    void choosing() {
        Campus campus = createCampus();
        String large = createCourse(campus.program(), 18);
        String small = createCourse(campus.program(), 3);
        String fitting = createCourse(campus.program(), 2);
        Learner student = createStudent(campus, createCurriculum(campus.program(), large, small, fitting));
        createRate(campus, TUITION);
        register(student, campus.odd());
        String plan = createPlan(student, campus.odd());
        String second = createLecturer(campus.program());
        choose(student, plan, createClass(campus.odd(), large, campus.lecturer(), 10, 1, 8)).expect(201);
        choose(student, plan, createClass(campus.odd(), small, campus.lecturer(), 10, 2, 8))
                .expect(422, "would have 21 credits, and 20 are allowed");
        choose(student, plan, createClass(campus.odd(), fitting, second, 10, 1, 9)).expect(422, "meets at the same time as");
        Map<String, Object> other = with(
                courseClass(campus.odd(), large, second, 10, meeting(null, 3, "08:00", "09:00")), "name", "B");
        choose(student, plan, post(admin, "/v1/classes", other).expect(201).id()).expect(422);
        choose(student, plan, createClass(campus.odd(), createCourse(campus.program(), 2), second, 10, 4, 8))
                .expect(422, "isn't in the student's curriculum");
        choose(student, plan, createClass(campus.even(), fitting, second, 10, 4, 8)).expect(422, "another semester");
        JsonNode found = get(student.token(), "/v1/study_plans/" + plan).data();
        assertEquals(18, found.get("credits").asInt());
        assertEquals(20, found.get("maximum_credits").asInt());
    }

    @Test
    @DisplayName("KRS-06: a course is in a plan once")
    void courseOnce() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        register(student, campus.odd());
        String plan = createPlan(student, campus.odd());
        choose(student, plan, createClass(campus.odd(), course, campus.lecturer(), 10, 1, 8)).expect(201);
        Map<String, Object> other = with(
                courseClass(campus.odd(), course, campus.lecturer(), 10, meeting(null, 3, "08:00", "09:00")), "name", "B");
        choose(student, plan, post(admin, "/v1/classes", other).expect(201).id()).expect(422, "already has this course");
    }

    @Test
    @DisplayName("KRS-05: of 30 students who want 10 seats at once, 10 get one")
    void seats() throws Exception {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        String curriculum = createCurriculum(campus.program(), course);
        createRate(campus, TUITION);
        String classId = createClass(campus.odd(), course, campus.lecturer(), 10, 1, 8);
        List<Learner> students = new ArrayList<>();
        for (int index = 0; index < 30; index++) {
            students.add(createStudent(campus, curriculum));
        }
        students.forEach(student -> register(student, campus.odd()));
        Map<Learner, String> plans = new java.util.HashMap<>();
        students.forEach(student -> plans.put(student, createPlan(student, campus.odd())));
        List<Future<Answer>> answers;
        try (ExecutorService phones = Executors.newVirtualThreadPerTaskExecutor()) {
            answers = students.stream()
                    .map(student -> phones.submit(() -> choose(student, plans.get(student), classId)))
                    .toList();
        }
        int chosen = 0;
        for (Future<Answer> answer : answers) {
            if (answer.get().status() == 201) {
                chosen++;
            } else {
                answer.get().expect(422, "the class is full");
            }
        }
        assertEquals(10, chosen);
        assertEquals(10, get(admin, "/v1/classes/" + classId).get("enrolled_count").asInt());

        // a seat that is given back goes to someone else
        List<Learner> out = new ArrayList<>();
        Learner in = null;
        for (Learner student : students) {
            if (get(student.token(), "/v1/study_plans/" + plans.get(student)).get("enrollments").isEmpty()) {
                out.add(student);
            } else {
                in = student;
            }
        }
        String enrollment = get(in.token(), "/v1/study_plans/" + plans.get(in)).get("enrollments").get(0).get("id").asText();
        delete(out.getFirst().token(), "/v1/enrollments/" + enrollment).expect(404);
        delete(in.token(), "/v1/enrollments/" + enrollment).expect(200);
        choose(out.getFirst(), plans.get(out.getFirst()), classId).expect(201);
    }

    @Test
    @DisplayName("KRS-07, KRS-08: the advisor approves, or sends back with a reason")
    void approval() {
        Campus campus = createCampus();
        String course = createCourse(campus.program(), 3);
        Learner student = createStudent(campus, createCurriculum(campus.program(), course));
        createRate(campus, TUITION);
        register(student, campus.odd());
        String path = "/v1/study_plans/" + createPlan(student, campus.odd());
        String classId = createClass(campus.odd(), course, campus.lecturer(), 10, 1, 8);
        post(student.token(), path + "/submit", null).expect(422, "has no classes");
        post(student.token(), path + "/classes", body("class_id", classId)).expect(201);
        post(campus.lecturerToken(), path + "/approve", null).expect(422, "the study plan is draft");
        post(student.token(), path + "/submit", null).expect(200);
        post(student.token(), path + "/approve", null).expect(403);
        String other = signInAs(Role.LECTURER, createLecturer(campus.program()));
        post(other, path + "/approve", null).expect(404, "study plan not found");
        assertEquals(0, get(other, "/v1/study_plans").get("total").asInt());
        assertEquals(1, get(campus.lecturerToken(), "/v1/study_plans?status=submitted").get("total").asInt());
        assertEquals("take more", post(campus.lecturerToken(), path + "/send_back", body("note", "take more"))
                .expect(200).get("note").asText());
        post(student.token(), path + "/submit", null).expect(200);
        assertEquals("approved", post(campus.lecturerToken(), path + "/approve", null).expect(200).get("status").asText());
        post(campus.lecturerToken(), path + "/send_back", body("note", "x")).expect(422, "the study plan is approved");
        post(admin, path + "/send_back", body("note", "a class was cancelled")).expect(200);
        assertEquals(1, get(student.token(), "/v1/study_plans").get("total").asInt());
        get(signInAs(Role.FINANCE, null), path).expect(403);
    }
}
