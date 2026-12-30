package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.AcademicPeriod;
import com.roysitumorang.siakad.models.EventName;
import com.roysitumorang.siakad.models.Invoice;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.TuitionRate;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.InvoiceRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Tuition: rates, invoices and payments. Rules: docs/specs/08-tuition.md. */
public final class InvoiceService {
    private final Database database;
    private final InvoiceRepository invoiceRepository;
    private final AcademicService academicService;
    private final EventService eventService;
    private final CampusClock clock;

    public InvoiceService(
            Database database,
            InvoiceRepository invoiceRepository,
            AcademicService academicService,
            EventService eventService,
            CampusClock clock) {
        this.database = database;
        this.invoiceRepository = invoiceRepository;
        this.academicService = academicService;
        this.eventService = eventService;
        this.clock = clock;
    }

    public Page<TuitionRate> findRates(TuitionRate.Filter filter, PageRequest page) {
        return invoiceRepository.findRates(database, filter, page);
    }

    public TuitionRate createRate(TuitionRate.Input input, UUID createdBy) {
        academicService.findProgram(input.studyProgramId());
        return invoiceRepository.insertRate(database, input, createdBy, clock.now());
    }

    /** FEE-01: for the invoices made from now on. */
    public TuitionRate updateRate(UUID id, long amount, UUID updatedBy) {
        return invoiceRepository.updateRate(database, id, amount, updatedBy, clock.now())
                .orElseThrow(() -> ApplicationException.notFound("tuition rate"));
    }

    public Page<Invoice> findInvoices(Invoice.Filter filter, PageRequest page) {
        return invoiceRepository.findInvoices(database, filter, page);
    }

    public Invoice findInvoice(UUID id) {
        return invoiceRepository.findInvoice(database, id).orElseThrow(() -> ApplicationException.notFound("invoice"));
    }

    public List<Invoice.Payment> findPayments(UUID invoiceId) {
        findInvoice(invoiceId);
        return invoiceRepository.findPayments(database, invoiceId);
    }

    /** FEE-02: safe to run again, for students who came later or whose rate was missing. */
    public Invoice.Generated generate(UUID periodId, LocalDate dueOn, UUID createdBy) {
        AcademicPeriod period = academicService.findPeriod(periodId);
        if (period.term() == AcademicPeriod.Term.SHORT || period.closedAt() != null) {
            throw ApplicationException.ruleBroken("invoices are for a regular semester that isn't closed");
        }
        return database.inTransaction(transaction -> {
            int withoutRate = invoiceRepository.countWithoutRate(transaction, periodId);
            List<InvoiceRepository.Generated> invoices =
                    invoiceRepository.insertInvoices(transaction, periodId, dueOn, createdBy, clock.now());
            invoices.stream()
                    .filter(invoice -> invoice.status() == Invoice.Status.PAID)
                    .forEach(invoice -> eventService.publish(transaction, EventName.INVOICE_PAID, invoice.id()));
            return new Invoice.Generated(invoices.size(), withoutRate);
        });
    }

    /** FEE-05: a scholarship or a waiver. When nothing is left to pay, the invoice is paid. */
    public Invoice setDiscount(UUID id, Invoice.Discount discount, UUID updatedBy) {
        database.inTransaction(transaction -> {
            Invoice invoice = lockUnpaid(transaction, id);
            boolean isPaid = discount.discount() + invoice.paidAmount() == invoice.amount();
            invoiceRepository.updateDiscount(
                    transaction, id, discount, isPaid ? Invoice.Status.PAID : Invoice.Status.UNPAID, updatedBy,
                    clock.now());
            if (isPaid) {
                eventService.publish(transaction, EventName.INVOICE_PAID, id);
            }
            return null;
        });
        return findInvoice(id);
    }

    /** FEE-03: in one payment or in several. */
    public Invoice pay(UUID id, Invoice.Payment.Input input, UUID createdBy) {
        database.inTransaction(transaction -> {
            Invoice invoice = lockUnpaid(transaction, id);
            if (input.amount() > invoice.outstanding()) {
                throw ApplicationException.ruleBroken("only " + invoice.outstanding() + " is still owed");
            }
            boolean isPaid = input.amount() == invoice.outstanding();
            invoiceRepository.insertPayment(transaction, id, input, createdBy, clock.now());
            invoiceRepository.addPaidAmount(
                    transaction, id, input.amount(), isPaid ? Invoice.Status.PAID : Invoice.Status.UNPAID, createdBy,
                    clock.now());
            if (isPaid) {
                eventService.publish(transaction, EventName.INVOICE_PAID, id);
            }
            return null;
        });
        return findInvoice(id);
    }

    private Invoice lockUnpaid(SqlSession transaction, UUID id) {
        Invoice invoice = invoiceRepository.lockInvoice(transaction, id)
                .orElseThrow(() -> ApplicationException.notFound("invoice"));
        if (invoice.status() != Invoice.Status.UNPAID) {
            throw ApplicationException.ruleBroken("the invoice is " + invoice.status().value());
        }
        return invoice;
    }
}
