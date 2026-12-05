UPDATE staff_users
SET role = 'ORGANIZER'
WHERE role = 'STAFF';

ALTER TABLE staff_users
    ALTER COLUMN role SET DEFAULT 'DOOR_STAFF',
    DROP CONSTRAINT IF EXISTS staff_users_role_check,
    ADD CONSTRAINT staff_users_role_check CHECK (role IN ('ORGANIZER', 'DOOR_STAFF'));
