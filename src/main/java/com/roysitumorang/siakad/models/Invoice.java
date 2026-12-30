package com.roysitumorang.siakad.models;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The tuition of one student for one semester. */
public record Invoice(
        UUID id,
        UUID studentId,
        String studentNumber,
        String studentName,
        UUID periodId,
        String periodCode,
        long amount,
        long discount,
        String discountReason,
        long paidAmount,
        LocalDate dueOn,
        Status status,
        Instant createdAt,
        Instant updatedAt) {

    public enum Status implements TextValue { UNPAID, PAID, CANCELLED }

    public record Filter(UUID studentId, UUID periodId, Status status) {
    }

    /** What the student still owes. */
    public long outstanding() {
        return amount - discount - paidAmount;
    }

    /** @param withoutRate the students who got no invoice because nobody set their tuition rate */
    public record Generated(int created, int withoutRate) {
    }

    public record Payment(
            UUID id, UUID invoiceId, Method method, long amount, String reference, UUID createdBy, Instant createdAt) {

        public enum Method implements TextValue { CASH, BANK_TRANSFER, VIRTUAL_ACCOUNT }

        public record Input(Method method, long amount, String reference) {
        }
    }

    public record Discount(long discount, String reason) {
    }
}
