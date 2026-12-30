package com.roysitumorang.siakad.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.roysitumorang.siakad.models.Role;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Adds the records most tests need: a study program with a lecturer and courses, semesters, and students who paid.
 * Semesters can't overlap, so each {@link Campus} lives in a year of its own, and the clock travels there.
 */
abstract class CampusApiTest extends ApiTest {
    private static final AtomicInteger YEARS = new AtomicInteger(2030);
    protected static final long TUITION = 5_000_000;

    /** A study program and one academic year. */
    protected record Campus(int year, String program, String odd, String even, String lecturer, String lecturerToken) {
        LocalDate oddDay() {
            return LocalDate.of(year, 8, 16);
        }

        LocalDate evenDay() {
            return LocalDate.of(year + 1, 2, 16);
        }
    }

    protected record Learner(String id, String token, String number) {
    }

    /** 08:00 in Jakarta. */
    protected static void travelTo(LocalDate date) {
        CLOCK.set(Instant.parse(date + "T01:00:00Z"));
    }

    protected Campus createCampus() {
        int year = YEARS.getAndIncrement();
        String program = createProgram();
        String odd = post(admin, "/v1/academic_periods", period(year, "odd")).expect(201).id();
        String even = post(admin, "/v1/academic_periods", period(year, "even")).expect(201).id();
        String lecturer = createLecturer(program);
        Campus campus = new Campus(year, program, odd, even, lecturer, signInAs(Role.LECTURER, lecturer));
        travelTo(campus.oddDay());
        return campus;
    }

    protected Map<String, Object> period(int year, String term) {
        boolean isOdd = term.equals("odd");
        int next = year + 1;
        return body("year", year, "term", term,
                "starts_on", isOdd ? year + "-08-01" : next + "-02-01",
                "ends_on", isOdd ? next + "-01-31" : next + "-06-30",
                "plan_starts_on", isOdd ? year + "-07-20" : next + "-01-20",
                "plan_ends_on", isOdd ? year + "-08-31" : next + "-02-28",
                "grading_ends_on", isOdd ? next + "-02-10" : next + "-07-10");
    }

    protected Map<String, Object> program() {
        int number = next();
        String faculty = post(admin, "/v1/faculties", body("code", "F" + number, "name", "Faculty " + number))
                .expect(201).id();
        return body(
                "faculty_id", faculty, "code", String.format("%05d", number), "name", "Program " + number, "degree", "s1",
                "required_credits", 6, "minimum_gpa", 2.0, "normal_semesters", 8, "accreditation", "excellent",
                "accreditation_expires_on", "2099-12-31");
    }

    protected String createProgram() {
        return post(admin, "/v1/study_programs", program()).expect(201).id();
    }

    protected String createPosition(String jobType) {
        return post(admin, "/v1/positions", body("name", jobType + " " + next(), "job_type", jobType))
                .expect(201).id();
    }

    protected Map<String, Object> employee(String positionId) {
        int number = next();
        return body(
                "position_id", positionId, "employee_number", "E" + number, "full_name", "Employee " + number,
                "national_id_number", String.format("%016d", number), "birth_date", "1990-01-31",
                "phone", "0812000" + number, "joined_on", "2026-01-01");
    }

    protected String createEmployee(String jobType) {
        return post(admin, "/v1/employees", employee(createPosition(jobType))).expect(201).id();
    }

    protected Map<String, Object> lecturer(String programId) {
        return body("study_program_id", programId, "nuptk", String.format("%016d", next()),
                "lecturer_type", "permanent", "academic_rank", "lektor", "highest_degree", "s3");
    }

    protected String createLecturer(String programId) {
        String id = createEmployee("lecturer");
        put(admin, "/v1/employees/" + id + "/lecturer", lecturer(programId)).expect(200);
        return id;
    }

    protected Map<String, Object> course(String programId, int credits, String... prerequisiteIds) {
        int number = next();
        return body("study_program_id", programId, "code", "C" + number, "name", "Course " + number,
                "theory_credits", credits, "practice_credits", 0, "prerequisite_ids", List.of(prerequisiteIds));
    }

    protected String createCourse(String programId, int credits, String... prerequisiteIds) {
        return post(admin, "/v1/courses", course(programId, credits, prerequisiteIds)).expect(201).id();
    }

    /** All of them required, planned for semester 1. */
    protected String createCurriculum(String programId, String... courseIds) {
        List<Object> courses = new ArrayList<>();
        Arrays.stream(courseIds).forEach(id -> courses.add(body("course_id", id, "semester", 1)));
        return post(admin, "/v1/curricula", body(
                "study_program_id", programId, "name", "Curriculum " + next(), "start_year", 2027, "courses", courses))
                .expect(201).id();
    }

    protected String createRoom(int capacity) {
        return post(admin, "/v1/rooms", body("code", "R" + next(), "building", "A", "capacity", capacity))
                .expect(201).id();
    }

    protected Map<String, Object> meeting(String roomId, int weekday, String startsAt, String endsAt) {
        return body("room_id", roomId, "weekday", weekday, "starts_at", startsAt, "ends_at", endsAt);
    }

    protected Map<String, Object> courseClass(
            String periodId, String courseId, String lecturerId, int capacity, Object... meetings) {
        return body("period_id", periodId, "course_id", courseId, "name", "A", "capacity", capacity,
                "lecturer_ids", List.of(lecturerId), "meetings", List.of(meetings));
    }

    /** Online, at a time of its own as long as {@code weekday} and {@code hour} are. */
    protected String createClass(String periodId, String courseId, String lecturerId, int capacity, int weekday, int hour) {
        return post(admin, "/v1/classes", courseClass(periodId, courseId, lecturerId, capacity, meeting(
                null, weekday, String.format("%02d:00", hour), String.format("%02d:40", hour + 1)))).expect(201).id();
    }

    protected Map<String, Object> student(Campus campus, String curriculumId) {
        int number = next();
        return body(
                "full_name", "Student " + number, "national_id_number", String.format("9%015d", number),
                "birth_place", "Medan", "birth_date", "2009-05-17", "gender", "female", "mother_name", "Mother " + number,
                "email", "student" + number + "@example.ac.id", "phone", "0813" + number,
                "study_program_id", campus.program(), "curriculum_id", curriculumId, "entry_period_id", campus.odd(),
                "entry_path", "snbt", "advisor_id", campus.lecturer(), "tuition_group", 3,
                "password", base64("student-password"));
    }

    protected Learner createStudent(Campus campus, String curriculumId) {
        Answer created = post(admin, "/v1/students", student(campus, curriculumId)).expect(201);
        String number = created.get("student_number").asText();
        return new Learner(created.id(), signIn(number, "student-password"), number);
    }

    protected void createRate(Campus campus, long amount) {
        post(admin, "/v1/tuition_rates", body(
                "study_program_id", campus.program(), "entry_year", campus.year(), "tuition_group", 3, "amount", amount))
                .expect(201);
    }

    protected String createInvoice(Learner learner, String periodId) {
        post(admin, "/v1/invoices/generate", body("period_id", periodId, "due_on", "2099-01-01")).expect(201);
        return get(learner.token(), "/v1/invoices/mine?period_id=" + periodId).expect(200).rows().get(0).get("id").asText();
    }

    /** Pays the tuition and waits until the student is active in the semester. */
    protected void register(Learner learner, String periodId) {
        String invoice = createInvoice(learner, periodId);
        post(admin, "/v1/invoices/" + invoice + "/payments", body("method", "cash", "amount", TUITION)).expect(201);
        eventually("the student is active", () -> semester(learner, periodId) != null);
    }

    /** The student's semester, or null. */
    protected static JsonNode semester(Learner learner, String periodId) {
        for (JsonNode semester : get(learner.token(), "/v1/students/me/semesters").expect(200).data()) {
            if (semester.get("period_id").asText().equals(periodId)) {
                return semester;
            }
        }
        return null;
    }

    protected String createPlan(Learner learner, String periodId) {
        return post(learner.token(), "/v1/study_plans", body("period_id", periodId)).expect(201).id();
    }

    protected static Answer choose(Learner learner, String planId, String classId) {
        return post(learner.token(), "/v1/study_plans/" + planId + "/classes", body("class_id", classId));
    }

    /** From an open semester to an approved plan with these classes. */
    protected String takeClasses(Campus campus, Learner learner, String periodId, String... classIds) {
        String plan = createPlan(learner, periodId);
        for (String classId : classIds) {
            choose(learner, plan, classId).expect(201);
        }
        post(learner.token(), "/v1/study_plans/" + plan + "/submit", null).expect(200);
        post(campus.lecturerToken(), "/v1/study_plans/" + plan + "/approve", null).expect(200);
        return plan;
    }

    /** One final exam that is everything, and the same score for every student. Then the grades are published. */
    protected void grade(Campus campus, String classId, Object score) {
        String exam = put(campus.lecturerToken(), "/v1/classes/" + classId + "/assessments", body(
                "assessments", List.of(body("name", "UAS", "kind", "final_exam", "weight", 100))))
                .expect(200).data().get(0).get("id").asText();
        List<Object> scores = new ArrayList<>();
        get(campus.lecturerToken(), "/v1/classes/" + classId + "/gradebook").expect(200).get("rows").forEach(row ->
                scores.add(body("enrollment_id", row.get("enrollment_id").asText(), "score", score)));
        put(campus.lecturerToken(), "/v1/assessments/" + exam + "/scores", body("scores", scores)).expect(200);
        post(campus.lecturerToken(), "/v1/classes/" + classId + "/publish_grades", null).expect(200);
    }
}
