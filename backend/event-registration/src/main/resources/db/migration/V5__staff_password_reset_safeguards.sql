ALTER TABLE staff_users
    ADD COLUMN password_change_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN password_updated_at TIMESTAMPTZ;
