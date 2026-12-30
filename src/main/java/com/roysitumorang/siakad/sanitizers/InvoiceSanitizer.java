package com.roysitumorang.siakad.sanitizers;

import com.roysitumorang.siakad.models.Invoice;
import com.roysitumorang.siakad.models.Money;
import com.roysitumorang.siakad.models.TuitionRate;
import com.roysitumorang.siakad.router.RequestBody;
import java.time.LocalDate;
import java.util.UUID;

/** Reads the bodies of the tuition rate, invoice and payment routes. */
public final class InvoiceSanitizer {
    private InvoiceSanitizer() {
    }

    public record Generation(UUID periodId, LocalDate dueOn) {
    }

    public static TuitionRate.Input rate(RequestBody body) {
        TuitionRate.Input input = new TuitionRate.Input(
                body.uuid("study_program_id"),
                body.integer("entry_year", 1950, 2100),
                body.integer("tuition_group", 1, 20),
                body.money("amount"));
        body.finish();
        return input;
    }

    public static long amount(RequestBody body) {
        long amount = body.money("amount");
        body.finish();
        return amount;
    }

    public static Generation generation(RequestBody body) {
        Generation generation = new Generation(body.uuid("period_id"), body.date("due_on"));
        body.finish();
        return generation;
    }

    public static Invoice.Discount discount(RequestBody body) {
        Invoice.Discount discount = new Invoice.Discount(body.money("discount"), body.text("reason", 200));
        body.finish();
        return discount;
    }

    public static Invoice.Payment.Input payment(RequestBody body) {
        Invoice.Payment.Input input = new Invoice.Payment.Input(
                body.choice("method", Invoice.Payment.Method.class),
                body.number("amount", 1, Money.MAXIMUM),
                body.optionalText("reference", 100));
        // FEE-03: without it nobody finds the payment on the bank statement
        body.require(
                input.method() == null || input.method() == Invoice.Payment.Method.CASH || input.reference() != null,
                "reference",
                "is required unless the payment is in cash");
        body.finish();
        return input;
    }
}
