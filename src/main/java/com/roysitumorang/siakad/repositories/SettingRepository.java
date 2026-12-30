package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.CreditLimit;
import com.roysitumorang.siakad.models.GradeScale;
import com.roysitumorang.siakad.models.Setting;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Tables settings (always one row), grade_scales and credit_limits. */
public final class SettingRepository {
    private static final String COLUMNS = """
            university_name, address, phone, first_year_credits, short_term_credits, minimum_attendance_percent
            , passing_grade_point, maximum_leave_semesters, reminder_days, annual_leave_days""";

    public Setting find(SqlSession session) {
        return session.findExactlyOne(SettingRepository::map, "SELECT " + COLUMNS + " FROM settings");
    }

    public Setting update(SqlSession session, Setting setting, UUID updatedBy, Instant now) {
        return session.findExactlyOne(
                SettingRepository::map,
                """
                UPDATE settings SET
                    university_name = $1, address = $2, phone = $3, first_year_credits = $4, short_term_credits = $5
                    , minimum_attendance_percent = $6, passing_grade_point = $7, maximum_leave_semesters = $8
                    , reminder_days = $9, annual_leave_days = $10, updated_by = $11, updated_at = $12
                RETURNING """ + " " + COLUMNS,
                setting.universityName(), setting.address(), setting.phone(), setting.firstYearCredits(),
                setting.shortTermCredits(), setting.minimumAttendancePercent(), setting.passingGradePoint(),
                setting.maximumLeaveSemesters(), setting.reminderDays(), setting.annualLeaveDays(), updatedBy, now);
    }

    /** The best grade first. */
    public List<GradeScale> findGradeScales(SqlSession session) {
        return session.findAll(
                row -> new GradeScale(row.text("letter"), row.decimal("grade_point"), row.decimal("minimum_score")),
                "SELECT letter, grade_point, minimum_score FROM grade_scales ORDER BY minimum_score DESC");
    }

    public void replaceGradeScales(SqlSession session, List<GradeScale> scales) {
        session.execute("DELETE FROM grade_scales");
        for (GradeScale scale : scales) {
            session.execute(
                    "INSERT INTO grade_scales (letter, grade_point, minimum_score) VALUES ($1, $2, $3)",
                    scale.letter(), scale.gradePoint(), scale.minimumScore());
        }
    }

    public List<CreditLimit> findCreditLimits(SqlSession session) {
        return session.findAll(
                row -> new CreditLimit(row.decimal("minimum_gpa"), row.integer("maximum_credits")),
                "SELECT minimum_gpa, maximum_credits FROM credit_limits ORDER BY minimum_gpa DESC");
    }

    public void replaceCreditLimits(SqlSession session, List<CreditLimit> limits) {
        session.execute("DELETE FROM credit_limits");
        for (CreditLimit limit : limits) {
            session.execute(
                    "INSERT INTO credit_limits (minimum_gpa, maximum_credits) VALUES ($1, $2)",
                    limit.minimumGpa(), limit.maximumCredits());
        }
    }

    private static Setting map(ResultRow row) {
        return new Setting(
                row.text("university_name"),
                row.text("address"),
                row.text("phone"),
                row.integer("first_year_credits"),
                row.integer("short_term_credits"),
                row.integer("minimum_attendance_percent"),
                row.decimal("passing_grade_point"),
                row.integer("maximum_leave_semesters"),
                row.integer("reminder_days"),
                row.integer("annual_leave_days"));
    }
}
