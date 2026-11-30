CREATE TABLE events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    description TEXT,
    venue VARCHAR(255) NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    status VARCHAR(30) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_events_time_order CHECK (ends_at > starts_at)
);

CREATE TABLE staff_users (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'STAFF',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE registrations (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id BIGINT NOT NULL REFERENCES events(id),
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL CHECK (email = LOWER(email)),
    mobile VARCHAR(11) NOT NULL CHECK (mobile ~ '^09[0-9]{9}$'),
    ticket_code VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(30) NOT NULL CHECK (status IN ('CONFIRMED', 'CHECKED_IN')),
    registered_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    checked_in_at TIMESTAMPTZ,
    checked_in_by BIGINT REFERENCES staff_users(id),
    CONSTRAINT uq_registrations_event_email UNIQUE (event_id, email),
    CONSTRAINT chk_registrations_check_in_state CHECK (
        (status = 'CONFIRMED' AND checked_in_at IS NULL AND checked_in_by IS NULL)
        OR
        (status = 'CHECKED_IN' AND checked_in_at IS NOT NULL AND checked_in_by IS NOT NULL)
    )
);

CREATE INDEX idx_events_starts_at ON events (starts_at);
CREATE INDEX idx_registrations_event_status ON registrations (event_id, status);
