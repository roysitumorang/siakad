CREATE TABLE payments (
    id uuid NOT NULL PRIMARY KEY DEFAULT uuidv7()
    , invoice_id uuid NOT NULL REFERENCES invoices (id)
    , method text NOT NULL
    , amount bigint NOT NULL
    -- the bank's number of the transfer or the virtual account payment
    , reference text
    , created_by uuid REFERENCES users (id)
    , created_at bigint NOT NULL
    , CONSTRAINT payments_method_check CHECK (method IN ('cash', 'bank_transfer', 'virtual_account'))
    , CONSTRAINT payments_amount_check CHECK (amount > 0)
    -- the same transfer is written down once
    , CONSTRAINT payments_reference_key UNIQUE (method, reference)
);

CREATE INDEX payments_invoice_id_idx ON payments (invoice_id);
