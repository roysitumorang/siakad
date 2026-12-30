package com.roysitumorang.siakad.router;

import com.roysitumorang.siakad.config.ApplicationConfig;
import com.roysitumorang.siakad.controllers.AcademicController;
import com.roysitumorang.siakad.controllers.AttendanceController;
import com.roysitumorang.siakad.controllers.ClassController;
import com.roysitumorang.siakad.controllers.Controller;
import com.roysitumorang.siakad.controllers.CourseController;
import com.roysitumorang.siakad.controllers.EmployeeController;
import com.roysitumorang.siakad.controllers.GraduationController;
import com.roysitumorang.siakad.controllers.HealthController;
import com.roysitumorang.siakad.controllers.InvoiceController;
import com.roysitumorang.siakad.controllers.NotificationController;
import com.roysitumorang.siakad.controllers.PayrollController;
import com.roysitumorang.siakad.controllers.ReportController;
import com.roysitumorang.siakad.controllers.SettingController;
import com.roysitumorang.siakad.controllers.StudentController;
import com.roysitumorang.siakad.controllers.StudyPlanController;
import com.roysitumorang.siakad.controllers.UserController;
import com.roysitumorang.siakad.cron.Scheduler;
import com.roysitumorang.siakad.externals.KafkaTopics;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.helper.Log;
import com.roysitumorang.siakad.models.EventName;
import com.roysitumorang.siakad.repositories.AcademicRepository;
import com.roysitumorang.siakad.repositories.AttendanceRepository;
import com.roysitumorang.siakad.repositories.ClassRepository;
import com.roysitumorang.siakad.repositories.CourseRepository;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.EmployeeRepository;
import com.roysitumorang.siakad.repositories.EventRepository;
import com.roysitumorang.siakad.repositories.GradeRepository;
import com.roysitumorang.siakad.repositories.GraduationRepository;
import com.roysitumorang.siakad.repositories.InvoiceRepository;
import com.roysitumorang.siakad.repositories.Migrator;
import com.roysitumorang.siakad.repositories.NotificationRepository;
import com.roysitumorang.siakad.repositories.PayrollRepository;
import com.roysitumorang.siakad.repositories.ReportRepository;
import com.roysitumorang.siakad.repositories.SettingRepository;
import com.roysitumorang.siakad.repositories.StudentRepository;
import com.roysitumorang.siakad.repositories.StudyPlanRepository;
import com.roysitumorang.siakad.repositories.UserRepository;
import com.roysitumorang.siakad.services.AcademicService;
import com.roysitumorang.siakad.services.AttendanceService;
import com.roysitumorang.siakad.services.ClassService;
import com.roysitumorang.siakad.services.CourseService;
import com.roysitumorang.siakad.services.EmployeeService;
import com.roysitumorang.siakad.services.EventConsumer;
import com.roysitumorang.siakad.services.EventRelay;
import com.roysitumorang.siakad.services.EventService;
import com.roysitumorang.siakad.services.GradeService;
import com.roysitumorang.siakad.services.GraduationService;
import com.roysitumorang.siakad.services.InvoiceService;
import com.roysitumorang.siakad.services.NotificationService;
import com.roysitumorang.siakad.services.PayrollService;
import com.roysitumorang.siakad.services.ReportService;
import com.roysitumorang.siakad.services.ResultService;
import com.roysitumorang.siakad.services.SettingService;
import com.roysitumorang.siakad.services.StudentService;
import com.roysitumorang.siakad.services.StudyPlanService;
import com.roysitumorang.siakad.services.TokenService;
import com.roysitumorang.siakad.services.UserService;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalTime;
import java.util.List;

/**
 * Puts the application together: every repository, service and controller is made here, by hand, so this file shows
 * who needs whom. Then it starts and stops the parts in order.
 */
public final class Application implements AutoCloseable {
    private final ApplicationConfig config;
    private final Database database;
    private final EventRelay eventRelay;
    private final EventConsumer eventConsumer;
    private final Scheduler scheduler;
    private final Router router = new Router();
    private final ApiServer apiServer;
    private final Services services;

    /** The services, for the scheduled tasks and the tests. */
    public record Services(
            UserService users, EventService events, AcademicService academic, EmployeeService employees) {
    }

    public Application(ApplicationConfig config, Clock systemClock) throws IOException {
        this.config = config;
        CampusClock clock = new CampusClock(systemClock, config.timeZone());
        database = new Database(config.databaseUrl(), config.databaseMaxConnections());

        // repositories
        UserRepository userRepository = new UserRepository();
        EventRepository eventRepository = new EventRepository();
        SettingRepository settingRepository = new SettingRepository();
        NotificationRepository notificationRepository = new NotificationRepository();
        EmployeeRepository employeeRepository = new EmployeeRepository();
        AcademicRepository academicRepository = new AcademicRepository();
        StudentRepository studentRepository = new StudentRepository();
        InvoiceRepository invoiceRepository = new InvoiceRepository();
        StudyPlanRepository studyPlanRepository = new StudyPlanRepository();
        GradeRepository gradeRepository = new GradeRepository();

        // services
        TokenService tokenService = new TokenService(config.jwtIssuer(), config.rsaPrivateKey(), config.rsaPublicKey());
        UserService userService = new UserService(database, userRepository, tokenService, clock, config);
        EventService eventService = new EventService(database, eventRepository, clock);
        SettingService settingService = new SettingService(database, settingRepository, clock);
        NotificationService notificationService = new NotificationService(database, notificationRepository, clock);
        EmployeeService employeeService = new EmployeeService(
                database, employeeRepository, settingRepository, notificationService, clock);
        AttendanceService attendanceService = new AttendanceService(
                database, new AttendanceRepository(), settingRepository, employeeService, clock);
        PayrollService payrollService =
                new PayrollService(database, new PayrollRepository(), employeeRepository, clock);
        AcademicService academicService = new AcademicService(
                database, academicRepository, studentRepository, invoiceRepository, settingRepository, employeeService,
                notificationService, clock);
        CourseService courseService = new CourseService(database, new CourseRepository(), academicService, clock);
        StudentService studentService = new StudentService(
                database, studentRepository, userRepository, invoiceRepository, studyPlanRepository, settingRepository,
                academicService, courseService, employeeService, clock);
        InvoiceService invoiceService =
                new InvoiceService(database, invoiceRepository, academicService, eventService, clock);
        ClassService classService = new ClassService(
                database, new ClassRepository(), academicRepository, academicService, courseService, employeeService,
                clock);
        ResultService resultService =
                new ResultService(database, gradeRepository, studentRepository, settingRepository, clock);
        StudyPlanService studyPlanService = new StudyPlanService(
                database, studyPlanRepository, studentRepository, settingRepository, academicService, courseService,
                classService, studentService, resultService, clock);
        GradeService gradeService = new GradeService(
                database, gradeRepository, settingRepository, classService, academicService, eventService, clock);
        GraduationService graduationService = new GraduationService(
                database, new GraduationRepository(), studentRepository, invoiceRepository, settingRepository,
                academicService, courseService, studentService, resultService, clock);
        ReportService reportService = new ReportService(database, new ReportRepository(), academicService);
        services = new Services(userService, eventService, academicService, employeeService);

        // who listens to which event
        eventService
                .on(EventName.INVOICE_PAID, studentService::register)
                .on(EventName.CLASS_GRADED, resultService::updateClass)
                .on(EventName.GRADE_CORRECTED, resultService::updateStudent);

        // routes
        List<Controller> controllers = List.of(
                new HealthController(database),
                new UserController(userService),
                new SettingController(settingService),
                new NotificationController(notificationService),
                new AcademicController(academicService),
                new CourseController(courseService),
                new StudentController(studentService, resultService),
                new EmployeeController(employeeService),
                new AttendanceController(attendanceService),
                new PayrollController(payrollService),
                new InvoiceController(invoiceService),
                new ClassController(classService, gradeService),
                new StudyPlanController(studyPlanService),
                new GraduationController(graduationService),
                new ReportController(reportService));
        controllers.forEach(controller -> controller.mount(router));

        // background work
        eventRelay = new EventRelay(database, eventRepository, clock, config.kafkaBrokers(), config.kafkaPrefix());
        eventConsumer = new EventConsumer(eventService, config.kafkaBrokers(), config.kafkaPrefix());
        scheduler = new Scheduler(database, clock);
        apiServer = new ApiServer(config.port(), router, userService::authenticate);
    }

    public Services services() {
        return services;
    }

    public Router router() {
        return router;
    }

    public int port() {
        return apiServer.port();
    }

    /** Updates the schema, then starts the event threads, the scheduled tasks and the HTTP server. */
    public void start() {
        new Migrator(database).migrate();
        KafkaTopics.prepare(config.kafkaBrokers(), config.kafkaReplicationFactor(), config.kafkaPrefix());
        eventRelay.start();
        eventConsumer.start();
        scheduler
                .daily(LocalTime.of(6, 0), "remind", this::remind)
                .daily(LocalTime.of(2, 30), "clean up", () -> {
                    services.users().deleteExpiredTokens();
                    services.events().deleteOldProcessedEvents();
                });
        apiServer.start();
    }

    /** NTF-01: the daily warnings. Each looks at its own records, so one that fails doesn't stop the others. */
    public void remind() {
        List<Runnable> reminders = List.of(
                services.employees()::remindEndingContracts,
                services.academic()::remindExpiringAccreditations,
                services.academic()::remindLateGrades);
        for (Runnable reminder : reminders) {
            try {
                reminder.run();
            } catch (RuntimeException exception) {
                Log.error("Application-remind", "ErrRemind", exception);
            }
        }
    }

    /** Stops in the opposite order, so that running requests can still finish their work. */
    @Override
    public void close() throws Exception {
        apiServer.stop(config.shutdownTimeout());
        scheduler.close();
        eventConsumer.close();
        eventRelay.close();
        database.close();
    }
}
