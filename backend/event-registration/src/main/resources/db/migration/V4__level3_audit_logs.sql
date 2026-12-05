CREATE TABLE audit_logs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    staff_user_id BIGINT NOT NULL REFERENCES staff_users(id),
    action VARCHAR(50) NOT NULL,
    target_type VARCHAR(50) NOT NULL,
    target_id BIGINT NOT NULL,
    details TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_created_at_id
    ON audit_logs (created_at DESC, id DESC);

CREATE INDEX idx_audit_logs_target
    ON audit_logs (target_type, target_id, created_at DESC);
