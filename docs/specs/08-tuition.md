# Tuition

What a semester costs (UKT), who owes it, and who paid. Paying is what registers a student for the semester.

## Words

- **Tuition rate**: by program, year of entry and tuition group (golongan UKT).
- **Invoice**: one student, one semester.

  ```
  unpaid ──▶ paid
     └─────▶ cancelled
  ```

## Rules

- **FEE-01** There is one rate per program, year of entry and group. A new amount is for invoices made from then on.
- **FEE-02** Invoices are made for all students of the university at once: everyone who studies, had entered by the semester, isn't on leave and has no invoice yet. Running it again only adds who is missing. `without_rate` counts the students who got none because their rate is missing. A short term has no invoices.
- **FEE-03** An invoice is paid in one payment or in several, never more than is owed, also when two come at once. Every payment but cash has a reference, and each reference is written down once.
- **FEE-04** When nothing is left to pay, the event `invoice.paid` makes the student `active` in the semester, a moment later. Then they can make a study plan.
- **FEE-05** A discount (a scholarship such as KIP-K, or a waiver) has a reason. A full one pays the invoice.
- **FEE-06** Closing the semester cancels the unpaid invoices on which nothing was paid. One that was paid in part stays, and has to be paid before graduating.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /v1/tuition_rates` | admin, finance | filters: `study_program_id`, `entry_year` |
| `POST /v1/tuition_rates` | admin, finance | `study_program_id`, `entry_year`, `tuition_group`, `amount` |
| `PUT /v1/tuition_rates/{id}` | admin, finance | `amount` |
| `GET /v1/invoices` | admin, finance | filters: `student_id`, `period_id`, `status` |
| `POST /v1/invoices/generate` | admin, finance | `period_id`, `due_on`; answers `created` and `without_rate` |
| `GET /v1/invoices/mine` | admin, student | filters: `period_id`, `status` |
| `GET /v1/invoices/{id}` | admin, finance | one invoice |
| `PUT /v1/invoices/{id}/discount` | admin, finance | `discount`, `reason` |
| `GET /v1/invoices/{id}/payments` | admin, finance | the first one first |
| `POST /v1/invoices/{id}/payments` | admin, finance | `method` (`cash`, `bank_transfer`, `virtual_account`), `amount`, `reference` |

## Example

```json
POST /v1/invoices/{id}/payments
{"method": "virtual_account", "amount": 5000000, "reference": "8808271551010001"}
```

## Where to look

`InvoiceController` → `InvoiceSanitizer` → `InvoiceService` → `InvoiceRepository`; `StudentService.register` handles the event. The constraint `invoices_paid_amount_check` is the last word on FEE-03. Tables: `tuition_rates`, `invoices`, `payments`. Tests: `StudentApiTest`, `AcademicApiTest` for FEE-06.
