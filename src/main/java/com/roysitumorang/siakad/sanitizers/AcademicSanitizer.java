package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.Course;
import com.roysitumorang.siakad.models.Curriculum;
import com.roysitumorang.siakad.models.Faculty;
import com.roysitumorang.siakad.models.Room;
import com.roysitumorang.siakad.models.StudyProgram;
import com.roysitumorang.siakad.router.RequestBody;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Reads the bodies of the faculty, study program, course, curriculum, room and semester routes. */
public final class AcademicSanitizer {
    private static final int FIRST_YEAR = 1950;
    private static final int LAST_YEAR = 2100;

    private AcademicSanitizer() {
    }

    public static Faculty.Input faculty(RequestBody body) {
        Faculty.Input input = new Faculty.Input(
                body.text("code", 20), body.text("name", 100), body.optionalUuid("dean_id"));
        body.finish();
        return input;
    }

    public static StudyProgram.Input studyProgram(RequestBody body) {
        StudyProgram.Input input = new StudyProgram.Input(
                body.uuid("faculty_id"),
                body.text("code", 6),
                body.text("name", 100),
                body.choice("degree", StudyProgram.Degree.class),
                body.optionalUuid("head_id"),
                body.integer("required_credits", 1, 300),
                body.decimal("minimum_gpa", 0, 4),
                body.integer("normal_semesters", 1, 14),
                body.choice("accreditation", StudyProgram.Accreditation.class),
                body.optionalDate("accreditation_expires_on"));
        // ACD-01
        body.require(input.code() == null || input.code().matches("\\d{2,6}"), "code", "must be 2 to 6 digits");
        body.require(
                input.accreditation() == null
                        || (input.accreditation() == StudyProgram.Accreditation.NONE)
                                == (input.accreditationExpiresOn() == null),
                "accreditation_expires_on",
                "is required for an accredited program, and must be empty for another");
        body.finish();
        return input;
    }

    public static Course.Input course(RequestBody body) {
        Course.Input input = new Course.Input(
                body.optionalUuid("study_program_id"),
                body.text("code", 20),
                body.text("name", 150),
                body.integer("theory_credits", 0, 20),
                body.integer("practice_credits", 0, 20),
                body.uuids("prerequisite_ids", 0, 10));
        // ACD-02
        body.require(
                input.theoryCredits() + input.practiceCredits() > 0,
                "theory_credits",
                "and practice_credits must be at least 1 together");
        body.finish();
        return input;
    }

    public static Curriculum.Input curriculum(RequestBody body) {
        UUID studyProgramId = body.uuid("study_program_id");
        String name = body.text("name", 100);
        int startYear = body.integer("start_year", FIRST_YEAR, LAST_YEAR);
        List<Curriculum.ItemInput> courses = new ArrayList<>();
        for (RequestBody item : body.children("courses", 1, 200)) {
            courses.add(new Curriculum.ItemInput(
                    item.uuid("course_id"), item.integer("semester", 1, 14), item.flag("is_required", true)));
        }
        body.finish();
        long different = courses.stream().map(Curriculum.ItemInput::courseId).distinct().count();
        body.require(different == courses.size(), "courses", "must name each course once");
        body.finish();
        return new Curriculum.Input(studyProgramId, name, startYear, courses);
    }

    public static Room.Input room(RequestBody body) {
        Room.Input input = new Room.Input(
                body.text("code", 20), body.text("building", 100), body.integer("capacity", 1, 10_000));
        body.finish();
        return input;
    }

    public static AcademicPeriod.Input period(RequestBody body) {
        AcademicPeriod.Input input = new AcademicPeriod.Input(
                body.integer("year", FIRST_YEAR, LAST_YEAR),
                body.choice("term", AcademicPeriod.Term.class),
                body.date("starts_on"),
                body.date("ends_on"),
                body.date("plan_starts_on"),
                body.date("plan_ends_on"),
                body.date("grading_ends_on"));
        body.finish();
        // ACD-05
        body.require(input.startsOn().isBefore(input.endsOn()), "ends_on", "must be after starts_on");
        body.require(
                !input.planEndsOn().isBefore(input.planStartsOn()), "plan_ends_on", "must not be before plan_starts_on");
        body.require(!input.planEndsOn().isAfter(input.endsOn()), "plan_ends_on", "must not be after ends_on");
        body.require(
                !input.gradingEndsOn().isBefore(input.startsOn()), "grading_ends_on", "must not be before starts_on");
        body.finish();
        return input;
    }
}
