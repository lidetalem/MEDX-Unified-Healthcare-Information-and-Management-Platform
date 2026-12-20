CREATE TABLE audit_log (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT       REFERENCES institution(id),
    user_id         BIGINT       REFERENCES app_user(id),
    username        VARCHAR(50),
    role            VARCHAR(30),
    action          VARCHAR(40)  NOT NULL,
    entity_type     VARCHAR(30),
    entity_id       BIGINT,
    patient_id      BIGINT,
    http_method     VARCHAR(10),
    path            VARCHAR(200),
    status_code     INT,
    outcome         VARCHAR(10)  NOT NULL,
    ip_address      VARCHAR(45),
    details         VARCHAR(300),
    created_at      TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_institution ON audit_log (institution_id, created_at DESC);
CREATE INDEX idx_audit_patient     ON audit_log (patient_id, created_at DESC) WHERE patient_id IS NOT NULL;
CREATE INDEX idx_audit_user        ON audit_log (user_id, created_at DESC);
CREATE INDEX idx_audit_outcome     ON audit_log (outcome, created_at DESC);

-- Append-only: the database itself refuses to change or remove audit entries
CREATE FUNCTION audit_log_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_log is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_log_immutable
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION audit_log_immutable();