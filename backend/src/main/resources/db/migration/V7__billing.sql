-- Per-institution counters for invoice and receipt numbers
CREATE TABLE billing_counter (
    institution_id  BIGINT      NOT NULL REFERENCES institution(id),
    counter_type    VARCHAR(10) NOT NULL,
    last_number     BIGINT      NOT NULL,
    PRIMARY KEY (institution_id, counter_type)
);

-- Fees such as "General consultation"
CREATE TABLE service_item (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT        NOT NULL REFERENCES institution(id),
    name            VARCHAR(100)  NOT NULL,
    price           NUMERIC(10,2) NOT NULL DEFAULT 0,
    auto_add        BOOLEAN       NOT NULL DEFAULT FALSE,
    is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP     NOT NULL DEFAULT now(),
    CONSTRAINT chk_service_price CHECK (price >= 0)
);
CREATE UNIQUE INDEX uq_service_item_name ON service_item (institution_id, lower(name));

CREATE TABLE invoice (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT         NOT NULL REFERENCES institution(id),
    invoice_no      VARCHAR(20)    NOT NULL,
    patient_id      BIGINT         NOT NULL REFERENCES patient(id),
    encounter_id    BIGINT         NOT NULL REFERENCES encounter(id),
    status          VARCHAR(20)    NOT NULL,
    total           NUMERIC(12,2)  NOT NULL DEFAULT 0,
    amount_paid     NUMERIC(12,2)  NOT NULL DEFAULT 0,
    void_reason     VARCHAR(200),
    voided_at       TIMESTAMP,
    created_by      BIGINT         REFERENCES app_user(id),
    created_at      TIMESTAMP      NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT uq_invoice_no UNIQUE (institution_id, invoice_no),
    -- The database refuses invoices that are paid above their total
    CONSTRAINT chk_invoice_amounts CHECK (total >= 0 AND amount_paid >= 0 AND amount_paid <= total)
);
-- One active (non-void) invoice per consultation
CREATE UNIQUE INDEX uq_invoice_encounter ON invoice (encounter_id) WHERE status <> 'VOID';
CREATE INDEX idx_invoice_list ON invoice (institution_id, status, created_at DESC);
CREATE INDEX idx_invoice_patient ON invoice (patient_id, created_at DESC);

CREATE TABLE invoice_item (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT         NOT NULL REFERENCES institution(id),
    invoice_id      BIGINT         NOT NULL REFERENCES invoice(id),
    item_type       VARCHAR(12)    NOT NULL,
    source_id       BIGINT,
    description     VARCHAR(200)   NOT NULL,
    quantity        INT            NOT NULL,
    unit_price      NUMERIC(10,2)  NOT NULL,
    line_total      NUMERIC(12,2)  NOT NULL,
    created_at      TIMESTAMP      NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_invoice_item_qty CHECK (quantity > 0 AND unit_price >= 0 AND line_total >= 0)
);
CREATE INDEX idx_invoice_item_invoice ON invoice_item (invoice_id);

CREATE TABLE payment (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT         NOT NULL REFERENCES institution(id),
    invoice_id      BIGINT         NOT NULL REFERENCES invoice(id),
    amount          NUMERIC(12,2)  NOT NULL,
    method          VARCHAR(20)    NOT NULL,
    reference       VARCHAR(100),
    receipt_no      VARCHAR(20)    NOT NULL,
    received_by     BIGINT         REFERENCES app_user(id),
    paid_at         TIMESTAMP      NOT NULL,
    created_at      TIMESTAMP      NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_payment_amount CHECK (amount > 0),
    CONSTRAINT uq_receipt_no UNIQUE (institution_id, receipt_no)
);
CREATE INDEX idx_payment_invoice ON payment (invoice_id);
CREATE INDEX idx_payment_day ON payment (institution_id, paid_at);