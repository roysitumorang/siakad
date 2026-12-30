package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.models.CreditLimit;
import com.roysitumorang.siakad.models.GradeScale;
import com.roysitumorang.siakad.models.Setting;
import com.roysitumorang.siakad.router.RequestBody;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Reads the bodies of the setting, grading scale and credit limit routes. */
public final class SettingSanitizer {
    private SettingSanitizer() {
    }

    public static Setting setting(RequestBody body) {
        Setting setting = new Setting(
                body.text("university_name", 100),
                body.optionalText("address", 500),
                body.optionalText("phone", 30),
                body.integer("first_year_credits", 1, 30),
                body.integer("short_term_credits", 1, 30),
                body.integer("minimum_attendance_percent", 0, 100),
                body.decimal("passing_grade_point", 0, 4),
                body.integer("maximum_leave_semesters", 0, 14),
                body.integer("reminder_days", 1, 365),
                body.integer("annual_leave_days", 0, 365));
        body.finish();
        return setting;
    }

    public static List<GradeScale> gradeScales(RequestBody body) {
        List<GradeScale> scales = new ArrayList<>();
        for (RequestBody item : body.children("grade_scales", 2, 20)) {
            scales.add(new GradeScale(
                    item.text("letter", 3), item.decimal("grade_point", 0, 4), item.decimal("minimum_score", 0, 100)));
        }
        body.finish();
        // MST-02: every score from 0 to 100 has one grade, and a better score never a worse one
        for (int index = 1; index < scales.size(); index++) {
            body.require(
                    scales.get(index).minimumScore().compareTo(scales.get(index - 1).minimumScore()) < 0
                            && scales.get(index).gradePoint().compareTo(scales.get(index - 1).gradePoint()) < 0,
                    "grade_scales",
                    "must go from the best grade to the worst");
        }
        body.require(isZero(scales.get(scales.size() - 1).minimumScore()), "grade_scales", "must end at minimum_score 0");
        body.finish();
        return scales;
    }

    public static List<CreditLimit> creditLimits(RequestBody body) {
        List<CreditLimit> limits = new ArrayList<>();
        for (RequestBody item : body.children("credit_limits", 1, 20)) {
            limits.add(new CreditLimit(item.decimal("minimum_gpa", 0, 4), item.integer("maximum_credits", 1, 30)));
        }
        body.finish();
        // MST-03
        for (int index = 1; index < limits.size(); index++) {
            body.require(
                    limits.get(index).minimumGpa().compareTo(limits.get(index - 1).minimumGpa()) < 0,
                    "credit_limits",
                    "must go from the highest minimum_gpa to the lowest");
        }
        body.require(isZero(limits.get(limits.size() - 1).minimumGpa()), "credit_limits", "must end at minimum_gpa 0");
        body.finish();
        return limits;
    }

    private static boolean isZero(BigDecimal value) {
        return value.signum() == 0;
    }
}
