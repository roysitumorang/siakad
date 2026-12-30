package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Invoice;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.TuitionRate;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tables tuition_rates, invoices and payments. */
public final class InvoiceRepository {
    private static final String RATE_COLUMNS = """
            tuition_rates.id, tuition_rates.study_program_id, tuition_rates.entry_year, tuition_rates.tuition_group
            , tuition_rates.amount, tuition_rates.created_at, tuition_rates.updated_at""";
    private static final PageQuery RATE_PAGE = new PageQuery(
            "tuition_rates",
            RATE_COLUMNS,
            "",
            "tuition_rates.entry_year DESC, tuition_rates.study_program_id, tuition_rates.tuition_group, tuition_rates.id");
    private static final String COLUMNS = """
            invoices.id, invoices.student_id, students.student_number, students.full_name AS student_name
            , invoices.period_id, academic_periods.code AS period_code, invoices.amount, invoices.discount
            , invoices.discount_reason, invoices.paid_amount, invoices.due_on, invoices.status, invoices.created_at
            , invoices.updated_at""";
    private static final String JOINS = """
            JOIN students ON students.id = invoices.student_id
            JOIN academic_periods ON academic_periods.id = invoices.period_id""";
    private static final PageQuery PAGE = new PageQuery("invoices", COLUMNS, JOINS, "invoices.id DESC");

    // rates

    public Page<TuitionRate> findRates(SqlSession session, TuitionRate.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .addIfPresent("tuition_rates.study_program_id = ?", filter.studyProgramId())
                .addIfPresent("tuition_rates.entry_year = ?", filter.entryYear());
        return RATE_PAGE.find(session, conditions, page, InvoiceRepository::mapRate);
    }

    public TuitionRate insertRate(SqlSession session, TuitionRate.Input input, UUID createdBy, Instant now) {
        return session.findExactlyOne(
                InvoiceRepository::mapRate,
                """
                INSERT INTO tuition_rates (
                    study_program_id, entry_year, tuition_group, amount, created_by, created_at, updated_by, updated_at
                ) VALUES ($1, $2, $3, $4, $5, $6, $5, $6)
                RETURNING """ + " " + RATE_COLUMNS,
                input.studyProgramId(), input.entryYear(), input.tuitionGroup(), input.amount(), createdBy, now);
    }

    public Optional<TuitionRate> updateRate(SqlSession session, UUID id, long amount, UUID updatedBy, Instant now) {
        return session.findOne(
                InvoiceRepository::mapRate,
                "UPDATE tuition_rates SET amount = $1, updated_by = $2, updated_at = $3 WHERE id = $4 RETURNING "
                        + RATE_COLUMNS,
                amount, updatedBy, now, id);
    }

    // invoices

    public Page<Invoice> findInvoices(SqlSession session, Invoice.Filter filter, PageRequest page) {
        SqlConditions conditions = new SqlConditions()
                .addIfPresent("invoices.student_id = ?", filter.studentId())
                .addIfPresent("invoices.period_id = ?", filter.periodId())
                .addIfPresent("invoices.status = ?", filter.status());
        return PAGE.find(session, conditions, page, InvoiceRepository::map);
    }

    public Optional<Invoice> findInvoice(SqlSession session, UUID id) {
        return session.findOne(
                InvoiceRepository::map, "SELECT " + COLUMNS + " FROM invoices " + JOINS + " WHERE invoices.id = $1", id);
    }

    public Optional<Invoice> lockInvoice(SqlSession session, UUID id) {
        return session.findOne(
                InvoiceRepository::map,
                "SELECT " + COLUMNS + " FROM invoices " + JOINS + " WHERE invoices.id = $1 FOR UPDATE OF invoices",
                id);
    }

    /** The students who should pay for the semester $1: entered by then, still studying, not on leave, no invoice. */
    private static final String WITHOUT_INVOICE = """
             FROM students
            JOIN academic_periods AS entry ON entry.id = students.entry_period_id
            JOIN academic_periods AS period ON period.id = $1
            LEFT JOIN tuition_rates
                ON tuition_rates.study_program_id = students.study_program_id
                AND tuition_rates.entry_year = entry.year
                AND tuition_rates.tuition_group = students.tuition_group
            WHERE students.status = 'active'
                AND entry.starts_on <= period.starts_on
                AND NOT EXISTS (
                    SELECT 1 FROM student_semesters
                    WHERE student_semesters.student_id = students.id AND student_semesters.period_id = $1
                        AND student_semesters.status = 'on_leave'
                )
                AND NOT EXISTS (
                    SELECT 1 FROM invoices
                    WHERE invoices.student_id = students.id AND invoices.period_id = $1 AND invoices.status <> 'cancelled'
                )
            """;

    public int countWithoutRate(SqlSession session, UUID periodId) {
        return session.findExactlyOne(
                row -> Math.toIntExact(row.number("total")),
                "SELECT count(*) AS total" + WITHOUT_INVOICE + "AND tuition_rates.id IS NULL",
                periodId);
    }

    /** FEE-02: one statement for the whole university. Answers the new invoices; one of 0 rupiah is paid already. */
    public List<Generated> insertInvoices(SqlSession session, UUID periodId, LocalDate dueOn, UUID createdBy, Instant now) {
        return session.findAll(
                row -> new Generated(row.uuid("id"), row.choice("status", Invoice.Status.class)),
                """
                INSERT INTO invoices (
                    student_id, period_id, amount, due_on, status, created_by, created_at, updated_by, updated_at
                )
                SELECT students.id, $1, tuition_rates.amount, $2::date
                    , CASE WHEN tuition_rates.amount = 0 THEN 'paid' ELSE 'unpaid' END, $3::uuid, $4::bigint, $3, $4
                """ + WITHOUT_INVOICE + """
                AND tuition_rates.id IS NOT NULL
                RETURNING id, status""",
                periodId, dueOn, createdBy, now);
    }

    public record Generated(UUID id, Invoice.Status status) {
    }

    public void updateDiscount(
            SqlSession session, UUID id, Invoice.Discount discount, Invoice.Status status, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE invoices SET
                    discount = $1, discount_reason = $2, status = $3, updated_by = $4, updated_at = $5
                WHERE id = $6""",
                discount.discount(), discount.reason(), status, updatedBy, now, id);
    }

    public void addPaidAmount(
            SqlSession session, UUID id, long amount, Invoice.Status status, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE invoices SET paid_amount = paid_amount + $1, status = $2, updated_by = $3, updated_at = $4
                WHERE id = $5""",
                amount, status, updatedBy, now, id);
    }

    /** FEE-06: the unpaid invoices of a semester on which nothing was paid. */
    public void cancelUntouched(SqlSession session, UUID periodId, UUID updatedBy, Instant now) {
        session.execute(
                """
                UPDATE invoices SET status = 'cancelled', updated_by = $1, updated_at = $2
                WHERE period_id = $3 AND status = 'unpaid' AND paid_amount = 0""",
                updatedBy, now, periodId);
    }

    /** Returns the student's invoice of the semester that isn't cancelled, and locks it. */
    public Optional<Invoice> lockInvoiceOf(SqlSession session, UUID studentId, UUID periodId) {
        return session.findOne(
                InvoiceRepository::map,
                "SELECT " + COLUMNS + " FROM invoices " + JOINS + """
                 WHERE invoices.student_id = $1 AND invoices.period_id = $2 AND invoices.status <> 'cancelled'
                FOR UPDATE OF invoices""",
                studentId, periodId);
    }

    public void cancel(SqlSession session, UUID id, UUID updatedBy, Instant now) {
        session.execute(
                "UPDATE invoices SET status = 'cancelled', updated_by = $1, updated_at = $2 WHERE id = $3",
                updatedBy, now, id);
    }

    public boolean hasUnpaid(SqlSession session, UUID studentId) {
        return session.findOne(
                row -> true,
                "SELECT id FROM invoices WHERE student_id = $1 AND status = 'unpaid' LIMIT 1",
                studentId).isPresent();
    }

    // payments

    public void insertPayment(SqlSession session, UUID invoiceId, Invoice.Payment.Input input, UUID createdBy, Instant now) {
        session.execute(
                """
                INSERT INTO payments (invoice_id, method, amount, reference, created_by, created_at)
                VALUES ($1, $2, $3, $4, $5, $6)""",
                invoiceId, input.method(), input.amount(), input.reference(), createdBy, now);
    }

    public List<Invoice.Payment> findPayments(SqlSession session, UUID invoiceId) {
        return session.findAll(
                row -> new Invoice.Payment(
                        row.uuid("id"),
                        row.uuid("invoice_id"),
                        row.choice("method", Invoice.Payment.Method.class),
                        row.number("amount"),
                        row.text("reference"),
                        row.uuid("created_by"),
                        row.time("created_at")),
                """
                SELECT id, invoice_id, method, amount, reference, created_by, created_at
                FROM payments
                WHERE invoice_id = $1
                ORDER BY id""",
                invoiceId);
    }

    private static TuitionRate mapRate(ResultRow row) {
        return new TuitionRate(
                row.uuid("id"),
                row.uuid("study_program_id"),
                row.integer("entry_year"),
                row.integer("tuition_group"),
                row.number("amount"),
                row.time("created_at"),
                row.time("updated_at"));
    }

    private static Invoice map(ResultRow row) {
        return new Invoice(
                row.uuid("id"),
                row.uuid("student_id"),
                row.text("student_number"),
                row.text("student_name"),
                row.uuid("period_id"),
                row.text("period_code"),
                row.number("amount"),
                row.number("discount"),
                row.text("discount_reason"),
                row.number("paid_amount"),
                row.date("due_on"),
                row.choice("status", Invoice.Status.class),
                row.time("created_at"),
                row.time("updated_at"));
    }
}
