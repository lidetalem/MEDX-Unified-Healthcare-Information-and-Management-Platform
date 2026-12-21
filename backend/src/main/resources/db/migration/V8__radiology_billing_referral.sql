-- ============================================================ radiology
CREATE TABLE radiology_exam (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT        NOT NULL REFERENCES institution(id),
    name            VARCHAR(100)  NOT NULL,
    modality        VARCHAR(15)   NOT NULL,
    price           NUMERIC(10,2) NOT NULL DEFAULT 0,
    is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP     NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_radiology_exam_name ON radiology_exam (institution_id, lower(name));

CREATE TABLE radiology_order (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT        NOT NULL REFERENCES institution(id),
    encounter_id    BIGINT        NOT NULL REFERENCES encounter(id),
    patient_id      BIGINT        NOT NULL REFERENCES patient(id),
    exam_id         BIGINT        NOT NULL REFERENCES radiology_exam(id),
    exam_name       VARCHAR(100)  NOT NULL,
    modality        VARCHAR(15)   NOT NULL,
    price           NUMERIC(10,2) NOT NULL,
    body_part       VARCHAR(80)   NOT NULL,
    clinical_reason VARCHAR(300)  NOT NULL,
    priority        VARCHAR(10)   NOT NULL,
    status          VARCHAR(15)   NOT NULL,
    cancel_reason   VARCHAR(200),
    ordered_by      BIGINT        NOT NULL REFERENCES app_user(id),
    ordered_at      TIMESTAMP     NOT NULL,
    scheduled_at    TIMESTAMP,
    performed_at    TIMESTAMP,
    performed_by    BIGINT        REFERENCES app_user(id),
    technique_notes VARCHAR(500),
    findings        VARCHAR(3000),
    impression      VARCHAR(1000),
    reported_at     TIMESTAMP,
    reported_by     BIGINT        REFERENCES app_user(id),
    created_at      TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP     NOT NULL DEFAULT now()
);
CREATE INDEX idx_radiology_status    ON radiology_order (institution_id, status, ordered_at);
CREATE INDEX idx_radiology_encounter ON radiology_order (encounter_id);
CREATE INDEX idx_radiology_patient   ON radiology_order (patient_id, ordered_at DESC);

-- ============================================================ attachments (lab reports, radiology images)
CREATE TABLE attachment (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT       NOT NULL REFERENCES institution(id),
    owner_type      VARCHAR(20)  NOT NULL,
    owner_id        BIGINT       NOT NULL,
    file_name       VARCHAR(200) NOT NULL,
    content_type    VARCHAR(100),
    size_bytes      BIGINT       NOT NULL,
    storage_key     VARCHAR(200) NOT NULL,
    uploaded_by     BIGINT       NOT NULL REFERENCES app_user(id),
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX idx_attachment_owner ON attachment (owner_type, owner_id);

-- ============================================================ referrals
CREATE TABLE referral (
    id                 BIGSERIAL PRIMARY KEY,
    institution_id     BIGINT       NOT NULL REFERENCES institution(id),
    encounter_id       BIGINT       NOT NULL REFERENCES encounter(id),
    patient_id         BIGINT       NOT NULL REFERENCES patient(id),
    global_patient_id  BIGINT       NOT NULL REFERENCES global_patient(id),
    to_institution_id  BIGINT       REFERENCES institution(id),
    to_department_id   BIGINT       REFERENCES department(id),
    to_doctor_id       BIGINT       REFERENCES app_user(id),
    specialty          VARCHAR(100),
    reason             VARCHAR(500) NOT NULL,
    attachments        VARCHAR(100),
    urgency            VARCHAR(10)  NOT NULL,
    status             VARCHAR(15)  NOT NULL,
    referred_by        BIGINT       NOT NULL REFERENCES app_user(id),
    response_note      VARCHAR(300),
    responded_by       BIGINT       REFERENCES app_user(id),
    responded_at       TIMESTAMP,
    created_at         TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX idx_referral_from ON referral (institution_id, status, created_at DESC);
CREATE INDEX idx_referral_to   ON referral (to_institution_id, status, created_at DESC);

-- ============================================================ billing
ALTER TABLE encounter ADD COLUMN billing_status VARCHAR(10) NOT NULL DEFAULT 'UNBILLED';

CREATE TABLE invoice (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT        NOT NULL REFERENCES institution(id),
    invoice_no      VARCHAR(20),
    patient_id      BIGINT        NOT NULL REFERENCES patient(id),
    encounter_id    BIGINT        REFERENCES encounter(id),
    status          VARCHAR(15)   NOT NULL,
    total           NUMERIC(12,2) NOT NULL DEFAULT 0,
    paid            NUMERIC(12,2) NOT NULL DEFAULT 0,
    void_reason     VARCHAR(200),
    created_by      BIGINT        NOT NULL REFERENCES app_user(id),
    created_at      TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP     NOT NULL DEFAULT now()
);
CREATE INDEX idx_invoice_status  ON invoice (institution_id, status, created_at DESC);
CREATE INDEX idx_invoice_patient ON invoice (patient_id, created_at DESC);
-- one live invoice per consultation
CREATE UNIQUE INDEX uq_invoice_encounter ON invoice (encounter_id) WHERE encounter_id IS NOT NULL AND status <> 'VOID';

CREATE TABLE invoice_item (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT        NOT NULL REFERENCES institution(id),
    invoice_id      BIGINT        NOT NULL REFERENCES invoice(id),
    category        VARCHAR(15)   NOT NULL,
    description     VARCHAR(200)  NOT NULL,
    quantity        INT           NOT NULL,
    unit_price      NUMERIC(10,2) NOT NULL,
    created_at      TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP     NOT NULL DEFAULT now()
);
CREATE INDEX idx_invoice_item_invoice ON invoice_item (invoice_id);

CREATE TABLE payment (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT        NOT NULL REFERENCES institution(id),
    invoice_id      BIGINT        NOT NULL REFERENCES invoice(id),
    receipt_no      VARCHAR(20),
    amount          NUMERIC(12,2) NOT NULL,
    method          VARCHAR(15)   NOT NULL,
    reference       VARCHAR(80),
    received_by     BIGINT        NOT NULL REFERENCES app_user(id),
    paid_at         TIMESTAMP     NOT NULL,
    created_at      TIMESTAMP     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP     NOT NULL DEFAULT now()
);
CREATE INDEX idx_payment_invoice ON payment (invoice_id);
CREATE INDEX idx_payment_time    ON payment (institution_id, paid_at DESC);
