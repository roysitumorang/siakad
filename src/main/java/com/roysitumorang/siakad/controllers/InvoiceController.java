package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.models.Invoice;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.TuitionRate;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;
import com.roysitumorang.siakad.sanitizers.InvoiceSanitizer;
import com.roysitumorang.siakad.services.InvoiceService;

/** Tuition rates, invoices and payments: the finance office, and students for their own. */
public final class InvoiceController implements Controller {
    private static final Access STAFF = Access.only(Role.FINANCE);

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @Override
    public void mount(Router router) {
        router.get("/v1/tuition_rates", STAFF, this::indexRates)
                .post("/v1/tuition_rates", STAFF, this::createRate)
                .put("/v1/tuition_rates/{id}", STAFF, this::updateRate)
                .get("/v1/invoices", STAFF, this::index)
                .post("/v1/invoices/generate", STAFF, this::generate)
                .get("/v1/invoices/mine", Access.only(Role.STUDENT), this::indexMine)
                .get("/v1/invoices/{id}", STAFF, this::show)
                .put("/v1/invoices/{id}/discount", STAFF, this::setDiscount)
                .get("/v1/invoices/{id}/payments", STAFF, this::indexPayments)
                .post("/v1/invoices/{id}/payments", STAFF, this::pay);
    }

    private Response indexRates(Request request) {
        TuitionRate.Filter filter = new TuitionRate.Filter(
                request.queryUuid("study_program_id"), request.queryInteger("entry_year"));
        return Response.ok(invoiceService.findRates(filter, request.page()));
    }

    private Response createRate(Request request) {
        TuitionRate.Input input = InvoiceSanitizer.rate(request.body());
        return Response.created("tuition rate created", invoiceService.createRate(input, request.currentUser().id()));
    }

    private Response updateRate(Request request) {
        long amount = InvoiceSanitizer.amount(request.body());
        return Response.ok(
                "tuition rate updated",
                invoiceService.updateRate(request.pathId("tuition rate"), amount, request.currentUser().id()));
    }

    private Response index(Request request) {
        return Response.ok(invoiceService.findInvoices(
                new Invoice.Filter(
                        request.queryUuid("student_id"),
                        request.queryUuid("period_id"),
                        request.queryChoice("status", Invoice.Status.class)),
                request.page()));
    }

    private Response indexMine(Request request) {
        return Response.ok(invoiceService.findInvoices(
                new Invoice.Filter(
                        request.currentUser().requireStudentId(),
                        request.queryUuid("period_id"),
                        request.queryChoice("status", Invoice.Status.class)),
                request.page()));
    }

    private Response generate(Request request) {
        InvoiceSanitizer.Generation input = InvoiceSanitizer.generation(request.body());
        return Response.created(
                "invoices created",
                invoiceService.generate(input.periodId(), input.dueOn(), request.currentUser().id()));
    }

    private Response show(Request request) {
        return Response.ok(invoiceService.findInvoice(request.pathId("invoice")));
    }

    private Response setDiscount(Request request) {
        Invoice.Discount discount = InvoiceSanitizer.discount(request.body());
        return Response.ok(
                "discount saved",
                invoiceService.setDiscount(request.pathId("invoice"), discount, request.currentUser().id()));
    }

    private Response indexPayments(Request request) {
        return Response.ok(invoiceService.findPayments(request.pathId("invoice")));
    }

    private Response pay(Request request) {
        Invoice.Payment.Input input = InvoiceSanitizer.payment(request.body());
        return Response.created(
                "payment saved", invoiceService.pay(request.pathId("invoice"), input, request.currentUser().id()));
    }
}
