CREATE TABLE invoices (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , student_id uuid NOT NULL REFERENCES students (id)
    , period_id uuid NOT NULL REFERENCES academic_periods (id)
    , amount bigint NOT NULL
    -- a scholarship or a waiver
    , discount bigint NOT NULL DEFAULT 0
    , discount_reason text
    , paid_amount bigint NOT NULL DEFAULT 0
    , due_on date NOT NULL
    , status text NOT NULL
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , updated_by uuid REFERENCES users (id)
    , updated_at bigint NOT NULL
    , CONSTRAINT invoices_status_check CHECK (status IN ('unpaid', 'paid', 'cancelled'))
    -- nobody pays more than is owed, also when two payments come at once
    , CONSTRAINT invoices_paid_amount_check CHECK (discount >= 0 AND paid_amount >= 0 AND discount + paid_amount <= amount)
);

CREATE UNIQUE INDEX invoices_period_key ON invoices (student_id, period_id) WHERE status <> 'cancelled';
CREATE INDEX invoices_period_id_idx ON invoices (period_id, status);
