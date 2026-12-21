-- ============================================================ institution onboarding
ALTER TABLE institution ADD COLUMN status           VARCHAR(20)   NOT NULL DEFAULT 'APPROVED';
ALTER TABLE institution ADD COLUMN contact_email    VARCHAR(120);
ALTER TABLE institution ADD COLUMN consultation_fee NUMERIC(10,2) NOT NULL DEFAULT 0;

-- ============================================================ global patient identity
CREATE SEQUENCE global_patient_seq START 1;

CREATE TABLE global_patient (
    id                    BIGSERIAL PRIMARY KEY,
    global_id             VARCHAR(20)  NOT NULL UNIQUE,
    first_name            VARCHAR(60)  NOT NULL,
    last_name             VARCHAR(60)  NOT NULL,
    gender                VARCHAR(10)  NOT NULL,
    date_of_birth         DATE         NOT NULL,
    phone                 VARCHAR(20)  NOT NULL,
    national_id           VARCHAR(40),
    activation_code_hash  VARCHAR(128),
    activation_expires_at TIMESTAMP,
    created_at            TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at            TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_global_patient_national_id ON global_patient (lower(national_id)) WHERE national_id IS NOT NULL;
CREATE INDEX idx_global_patient_phone ON global_patient (phone);
CREATE INDEX idx_global_patient_name  ON global_patient (lower(last_name), lower(first_name));

ALTER TABLE patient ADD COLUMN global_patient_id BIGINT REFERENCES global_patient(id);

-- every existing local patient becomes its own global identity
DO $$
DECLARE
    r   RECORD;
    gid BIGINT;
BEGIN
    FOR r IN SELECT * FROM patient WHERE global_patient_id IS NULL ORDER BY id LOOP
        INSERT INTO global_patient (global_id, first_name, last_name, gender, date_of_birth, phone)
        VALUES ('MNX-' || lpad(nextval('global_patient_seq')::text, 10, '0'),
                r.first_name, r.last_name, r.gender, r.date_of_birth, r.phone)
        RETURNING id INTO gid;
        UPDATE patient SET global_patient_id = gid WHERE id = r.id;
    END LOOP;
END $$;

ALTER TABLE patient ALTER COLUMN global_patient_id SET NOT NULL;
CREATE UNIQUE INDEX uq_patient_global_institution ON patient (global_patient_id, institution_id);

-- patient portal accounts and staff departments
ALTER TABLE app_user ADD COLUMN global_patient_id BIGINT REFERENCES global_patient(id);
CREATE UNIQUE INDEX uq_app_user_global_patient ON app_user (global_patient_id) WHERE global_patient_id IS NOT NULL;

-- ============================================================ departments
CREATE TABLE department (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT       NOT NULL REFERENCES institution(id),
    name            VARCHAR(100) NOT NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_department_name ON department (institution_id, lower(name));

ALTER TABLE app_user ADD COLUMN department_id BIGINT REFERENCES department(id);

-- ============================================================ queue
CREATE TABLE queue_counter (
    institution_id  BIGINT NOT NULL REFERENCES institution(id),
    department_id   BIGINT NOT NULL REFERENCES department(id),
    queue_date      DATE   NOT NULL,
    last_number     INT    NOT NULL,
    PRIMARY KEY (institution_id, department_id, queue_date)
);

CREATE TABLE queue_entry (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT       NOT NULL REFERENCES institution(id),
    patient_id      BIGINT       NOT NULL REFERENCES patient(id),
    department_id   BIGINT       NOT NULL REFERENCES department(id),
    doctor_id       BIGINT       NOT NULL REFERENCES app_user(id),
    appointment_id  BIGINT       REFERENCES appointment(id),
    encounter_id    BIGINT       REFERENCES encounter(id),
    queue_date      DATE         NOT NULL,
    ticket_number   INT          NOT NULL,
    priority        VARCHAR(10)  NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    reason          VARCHAR(200),
    created_by      BIGINT       REFERENCES app_user(id),
    called_at       TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uq_queue_ticket UNIQUE (institution_id, department_id, queue_date, ticket_number)
);
CREATE INDEX idx_queue_doctor ON queue_entry (institution_id, doctor_id, queue_date, status);
CREATE INDEX idx_queue_patient ON queue_entry (patient_id, queue_date);
-- a patient can have only one active ticket per day and department
CREATE UNIQUE INDEX uq_queue_active ON queue_entry (patient_id, department_id, queue_date)
    WHERE status IN ('WAITING', 'CALLED', 'IN_CONSULTATION');

-- ============================================================ cross-hospital access
CREATE TABLE access_request (
    id                     BIGSERIAL PRIMARY KEY,
    global_patient_id      BIGINT       NOT NULL REFERENCES global_patient(id),
    institution_id         BIGINT       NOT NULL REFERENCES institution(id),
    requested_by           BIGINT       NOT NULL REFERENCES app_user(id),
    purpose                VARCHAR(200) NOT NULL,
    scopes                 VARCHAR(100) NOT NULL,
    duration_hours         INT          NOT NULL,
    source                 VARCHAR(10)  NOT NULL DEFAULT 'REQUEST',
    referral_id            BIGINT,
    status                 VARCHAR(10)  NOT NULL,
    requested_at           TIMESTAMP    NOT NULL,
    decided_at             TIMESTAMP,
    expires_at             TIMESTAMP,
    revoked_at             TIMESTAMP,
    created_at             TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at             TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX idx_access_patient     ON access_request (global_patient_id, status);
CREATE INDEX idx_access_institution ON access_request (institution_id, status);
CREATE UNIQUE INDEX uq_access_pending ON access_request (global_patient_id, institution_id) WHERE status = 'PENDING';

-- ============================================================ notifications
CREATE TABLE notification (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT       NOT NULL REFERENCES app_user(id),
    type            VARCHAR(30)  NOT NULL,
    title           VARCHAR(150) NOT NULL,
    message         VARCHAR(500) NOT NULL,
    link            VARCHAR(120),
    is_read         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX idx_notification_user ON notification (user_id, is_read, created_at DESC);

-- ============================================================ audit log
CREATE TABLE audit_log (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT,
    username        VARCHAR(50),
    role            VARCHAR(30),
    institution_id  BIGINT,
    action          VARCHAR(40)  NOT NULL,
    entity_type     VARCHAR(40),
    entity_id       BIGINT,
    details         VARCHAR(300),
    ip_address      VARCHAR(45),
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_time        ON audit_log (created_at DESC);
CREATE INDEX idx_audit_institution ON audit_log (institution_id, created_at DESC);
CREATE INDEX idx_audit_action      ON audit_log (action, created_at DESC);
