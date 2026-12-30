package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Setting;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.SettingSanitizer;
import com.roysitumorang.siakad.services.SettingService;

/** The university's settings: read by everyone signed in, changed by an admin. */
public final class SettingController implements Controller {
    private final SettingService settingService;

    public SettingController(SettingService settingService) {
        this.settingService = settingService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/setting", Access.SIGNED_IN, this::show)
                .put("/v1/setting", Access.ADMIN, this::update)
                .get("/v1/grade_scales", Access.SIGNED_IN, this::indexGradeScales)
                .put("/v1/grade_scales", Access.ADMIN, this::replaceGradeScales)
                .get("/v1/credit_limits", Access.SIGNED_IN, this::indexCreditLimits)
                .put("/v1/credit_limits", Access.ADMIN, this::replaceCreditLimits);
    }

    private Response show(Request request) {
        return Response.ok(settingService.find());
    }

    private Response indexGradeScales(Request request) {
        return Response.ok(settingService.findGradeScales());
    }

    private Response replaceGradeScales(Request request) {
        return Response.ok(
                "grading scale updated",
                settingService.replaceGradeScales(SettingSanitizer.gradeScales(request.body())));
    }

    private Response indexCreditLimits(Request request) {
        return Response.ok(settingService.findCreditLimits());
    }

    private Response replaceCreditLimits(Request request) {
        return Response.ok(
                "credit limits updated",
                settingService.replaceCreditLimits(SettingSanitizer.creditLimits(request.body())));
    }

    private Response update(Request request) {
        Setting setting = SettingSanitizer.setting(request.body());
        return Response.ok("setting updated", settingService.update(setting, request.currentUser().id()));
    }
}
