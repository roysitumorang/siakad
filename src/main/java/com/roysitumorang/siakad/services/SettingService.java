package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.CreditLimit;
import com.roysitumorang.siakad.models.GradeScale;
import com.roysitumorang.siakad.models.Setting;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.SettingRepository;
import java.util.List;
import java.util.UUID;

/** The university's settings. Rules: docs/specs/02-settings.md. */
public final class SettingService {
    private final Database database;
    private final SettingRepository settingRepository;
    private final CampusClock clock;

    public SettingService(Database database, SettingRepository settingRepository, CampusClock clock) {
        this.database = database;
        this.settingRepository = settingRepository;
        this.clock = clock;
    }

    public Setting find() {
        return settingRepository.find(database);
    }

    public List<GradeScale> findGradeScales() {
        return settingRepository.findGradeScales(database);
    }

    /** MST-02: grades that were published before keep their letter and point. */
    public List<GradeScale> replaceGradeScales(List<GradeScale> scales) {
        database.inTransaction(transaction -> {
            settingRepository.replaceGradeScales(transaction, scales);
            return null;
        });
        return findGradeScales();
    }

    public List<CreditLimit> findCreditLimits() {
        return settingRepository.findCreditLimits(database);
    }

    public List<CreditLimit> replaceCreditLimits(List<CreditLimit> limits) {
        database.inTransaction(transaction -> {
            settingRepository.replaceCreditLimits(transaction, limits);
            return null;
        });
        return findCreditLimits();
    }

    public Setting update(Setting setting, UUID updatedBy) {
        return settingRepository.update(database, setting, updatedBy, clock.now());
    }
}
