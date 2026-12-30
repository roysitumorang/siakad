package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.models.Student;
import com.roysitumorang.siakad.router.RequestBody;
import java.util.UUID;

/** Reads the bodies of the student routes. */
public final class StudentSanitizer {
    private StudentSanitizer() {
    }

    /** What a leave of a semester (cuti akademik) needs. */
    public record SemesterLeave(UUID periodId, String reason) {
    }

    public static Student.Input newStudent(RequestBody body) {
        return read(body, UserSanitizer.optionalPassword(body));
    }

    public static Student.Input existingStudent(RequestBody body) {
        return read(body, null);
    }

    private static Student.Input read(RequestBody body, String password) {
        Student.Input input = new Student.Input(
                body.text("full_name", 100),
                body.text("national_id_number", 16),
                body.text("birth_place", 100),
                body.date("birth_date"),
                body.choice("gender", Student.Gender.class),
                body.text("mother_name", 100),
                readContact(body),
                body.uuid("study_program_id"),
                body.uuid("curriculum_id"),
                body.uuid("entry_period_id"),
                body.choice("entry_path", Student.EntryPath.class),
                body.optionalUuid("advisor_id"),
                body.integer("tuition_group", 1, 20),
                password);
        // STU-02
        body.require(
                input.nationalIdNumber() == null || input.nationalIdNumber().matches("\\d{16}"),
                "national_id_number",
                "must be 16 digits");
        body.finish();
        return input;
    }

    public static Student.Contact contact(RequestBody body) {
        Student.Contact contact = readContact(body);
        body.finish();
        return contact;
    }

    private static Student.Contact readContact(RequestBody body) {
        Student.Contact contact = new Student.Contact(
                body.text("email", 100), body.text("phone", 30), body.optionalText("address", 500));
        body.require(
                contact.email() == null || contact.email().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"),
                "email",
                "must be an e-mail address");
        return contact;
    }

    public static Student.Leaving leaving(RequestBody body) {
        Student.Leaving leaving = new Student.Leaving(
                body.choice("status", Student.Status.class), body.date("left_on"), body.text("reason", 500));
        // STU-06
        body.require(
                leaving.status() == null || leaving.status() == Student.Status.DROPPED_OUT
                        || leaving.status() == Student.Status.RESIGNED,
                "status",
                "must be dropped_out or resigned; a student graduates through /v1/graduations");
        body.finish();
        return leaving;
    }

    public static SemesterLeave semesterLeave(RequestBody body) {
        SemesterLeave leave = new SemesterLeave(body.uuid("period_id"), body.text("reason", 500));
        body.finish();
        return leave;
    }
}
