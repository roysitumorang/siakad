package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.models.Report;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.ReportRepository;
import java.util.List;
import java.util.UUID;

/** Reports for the management. Rules: docs/specs/14-reports.md. */
public final class ReportService {
    private final Database database;
    private final ReportRepository reportRepository;
    private final AcademicService academicService;

    public ReportService(Database database, ReportRepository reportRepository, AcademicService academicService) {
        this.database = database;
        this.reportRepository = reportRepository;
        this.academicService = academicService;
    }

    public List<Report.StudentCount> countStudents() {
        return reportRepository.countStudents(database);
    }

    public List<Report.Tuition> sumTuition(UUID periodId) {
        academicService.findPeriod(periodId);
        return reportRepository.sumTuition(database, periodId);
    }

    public List<Report.TeachingLoad> sumTeachingLoads(UUID periodId) {
        academicService.findPeriod(periodId);
        return reportRepository.sumTeachingLoads(database, periodId);
    }

    /** @param courseId null for all courses */
    public List<Report.GradeCount> countGrades(UUID periodId, UUID courseId) {
        academicService.findPeriod(periodId);
        return reportRepository.countGrades(database, periodId, courseId);
    }
}
