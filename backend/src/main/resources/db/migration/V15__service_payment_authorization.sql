-- Central service payment authorization. Builds on the existing invoice tables; no second billing system.
ALTER TABLE invoice_item ADD COLUMN source_type VARCHAR(20);
ALTER TABLE invoice_item ADD COLUMN source_id BIGINT;
ALTER TABLE invoice_item ADD COLUMN cancelled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE invoice_item ADD COLUMN auth_type VARCHAR(20);
ALTER TABLE invoice_item ADD COLUMN auth_reason VARCHAR(300);
ALTER TABLE invoice_item ADD COLUMN auth_reference VARCHAR(80);
ALTER TABLE invoice_item ADD COLUMN auth_by BIGINT REFERENCES app_user(id);
ALTER TABLE invoice_item ADD COLUMN auth_at TIMESTAMP;
CREATE INDEX idx_invoice_item_source ON invoice_item (institution_id, source_type, source_id);

-- Ledger of every payment, approval, revocation, release and cancellation.
CREATE TABLE clearance_event (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT        NOT NULL REFERENCES institution(id),
    invoice_id      BIGINT        NOT NULL REFERENCES invoice(id),
    invoice_item_id BIGINT        REFERENCES invoice_item(id),
    action          VARCHAR(20)   NOT NULL,
    basis           VARCHAR(20),
    amount          NUMERIC(12,2),
    reason          VARCHAR(300)  NOT NULL,
    staff_id        BIGINT        NOT NULL REFERENCES app_user(id),
    created_at      TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP     NOT NULL DEFAULT now()
);
CREATE INDEX idx_clearance_invoice ON clearance_event (institution_id, invoice_id, id);
CREATE INDEX idx_clearance_item ON clearance_event (invoice_item_id);
