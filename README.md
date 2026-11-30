# Event Registration System

## Development seed data

The backend inserts the demo events, sample registrations, and demo staff account when it starts. Seeding is repeatable and does not delete or reset existing rows. The `Cebu Product Builders Night 2026` event is seeded to capacity; `Cebu Dev Meetup 2026` remains available for registrations.

The local demo login is `demo.staff` / `your-demo-password`, matching the API specification example. Set `DEMO_STAFF_PASSWORD` in `backend/event-registration/.env` to override it. This default is for local development only and must not be used in production.