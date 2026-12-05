ALTER TABLE events
    DROP CONSTRAINT IF EXISTS events_status_check,
    ADD CONSTRAINT events_status_check CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED'));

ALTER TABLE registrations
    DROP CONSTRAINT IF EXISTS registrations_status_check,
    ADD CONSTRAINT registrations_status_check CHECK (status IN ('CONFIRMED', 'CHECKED_IN', 'WAITLISTED', 'CANCELLED'));

ALTER TABLE registrations
    DROP CONSTRAINT IF EXISTS chk_registrations_check_in_state,
    ADD CONSTRAINT chk_registrations_check_in_state CHECK (
        (status IN ('CONFIRMED', 'WAITLISTED', 'CANCELLED') AND checked_in_at IS NULL AND checked_in_by IS NULL)
        OR
        (status = 'CHECKED_IN' AND checked_in_at IS NOT NULL AND checked_in_by IS NOT NULL)
    );

ALTER TABLE registrations
    DROP CONSTRAINT IF EXISTS uq_registrations_event_email;

CREATE UNIQUE INDEX uq_registrations_event_active_email
    ON registrations (event_id, email)
    WHERE status IN ('CONFIRMED', 'CHECKED_IN', 'WAITLISTED');

CREATE INDEX idx_registrations_waitlist_fifo
    ON registrations (event_id, registered_at, id)
    WHERE status = 'WAITLISTED';
