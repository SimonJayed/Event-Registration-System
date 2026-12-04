# Event Registration System with QR Check-in

CubeTech Innovations Software Development Internship Assessment. A full-stack event registration, ticket lookup, and staff check-in system with QR ticket generation.

**Assessment Level Reached:** Level 1

## Technology Stack

- **Backend:** Java 21, Spring Boot 4.2.0, Maven (Wrapper), Spring Data JPA / Hibernate, PostgreSQL, Flyway, Spring Security
- **Frontend:** React 19, TypeScript, Vite 8, Tailwind CSS 4, React Router 7, Fetch API, `qrcode.react`

## Prerequisites

- **Java 21** (JDK 21)
- **PostgreSQL** (running locally on `localhost:5432`)
- **Node.js and npm**

Maven is included via the repository wrapper (`backend/event-registration/mvnw.cmd`).

## Database Setup

Create the PostgreSQL database expected by `backend/event-registration/src/main/resources/application.properties`:

```sql
CREATE DATABASE event_registration;
```

## Environment Configuration

1. **Backend environment:** Copy `backend/event-registration/.env.example` to `backend/event-registration/.env` and update the values for your local PostgreSQL instance:

   Variables in `backend/event-registration/.env.example`:
   - `DB_USERNAME`: PostgreSQL username (default fallback in `application.properties`: `postgres`)
   - `DB_PASSWORD`: PostgreSQL password (required)
   - `DEMO_STAFF_PASSWORD`: Password for the seeded `demo.staff` account (defaults to `your-demo-password` if unset)

2. **Frontend environment:** Copy `frontend/.env.example` to `frontend/.env`:

   Variables in `frontend/.env.example`:
   - `VITE_API_BASE_URL`: API base path used by the frontend client (defaults to `/api`)
   - `VITE_BACKEND_URL`: Target backend URL for Vite's `/api` dev proxy (defaults to `http://localhost:8080`)

## Migrations and Seed Data

Both schema migration and demo data seeding run automatically when the backend starts:

- **Flyway migrations:** `spring.flyway.enabled=true` applies `backend/event-registration/src/main/resources/db/migration/V1__create_initial_schema.sql` on startup.
- **Seed data:** `DemoDataSeeder` (`ApplicationRunner`) idempotently inserts demo records if missing without deleting or resetting existing rows:
  - `Cebu Dev Meetup 2026` (capacity `30`, `3` sample registrations, available for registration)
  - `Cebu Product Builders Night 2026` (capacity `20`, `20` sample registrations, full)
  - Demo staff account (`demo.staff`)

### Demo Staff Credentials

- **Username:** `demo.staff`
- **Password:** `your-demo-password` (or the value set in `DEMO_STAFF_PASSWORD` in `backend/event-registration/.env`)

These credentials are for local development only and must not be used in production.

## Running the Application

Start the backend and frontend in separate Windows PowerShell terminals from the repository root.

1. **Start the backend:**

   ```powershell
   cd backend\event-registration
   .\mvnw.cmd spring-boot:run
   ```

2. **Start the frontend:**

   ```powershell
   cd frontend
   npm ci
   npm run dev
   ```

## Verification Commands

- **Backend tests:**

  ```powershell
  cd backend\event-registration
  .\mvnw.cmd test
  ```

- **Frontend tests, lint, and production build:**

  ```powershell
  cd frontend
  npm test
  npm run lint
  npm run build
  ```

## Application URLs

- **Frontend (Vite dev server):** `http://localhost:5173`
- **Backend API:** `http://localhost:8080` (proxied via `http://localhost:5173/api` during local development)
- **Health check:** `http://localhost:8080/actuator/health`

### Frontend Routes

- `/` — Public published events list
- `/events/:eventId` — Event details and availability
- `/events/:eventId/register` — Attendee registration form
- `/tickets/confirmation` — Ticket confirmation and QR code display
- `/tickets/lookup` — Ticket retrieval by ticket code and email or mobile
- `/staff/login` — Staff sign-in
- `/staff` — Staff event selection dashboard
- `/staff/events/:eventId` — Staff manual ticket-code check-in
- `/staff/events/:eventId/attendees` — Searchable attendee list and totals

## Data Model Overview

Defined in `backend/event-registration/src/main/resources/db/migration/V1__create_initial_schema.sql`:

- **`events`**: `id`, `title`, `description`, `venue`, `starts_at`, `ends_at`, `capacity` (`> 0`), `status` (`DRAFT` | `PUBLISHED`), `created_at`, `updated_at`, with `ends_at > starts_at` check constraint.
- **`staff_users`**: `id`, `name`, `username` (unique), `password_hash` (BCrypt), `role` (default `STAFF`), `created_at`.
- **`registrations`**: `id`, `event_id` (FK to `events.id`), `full_name`, `email` (lowercase enforced), `mobile` (`^09[0-9]{9}$`), `ticket_code` (unique), `status` (`CONFIRMED` | `CHECKED_IN`), `registered_at`, `checked_in_at`, `checked_in_by` (FK to `staff_users.id`). Enforces unique `(event_id, email)` and check-in state consistency (`CONFIRMED` has null `checked_in_at` and `checked_in_by`; `CHECKED_IN` requires both).

## Completed Level 1 Features

- **Public event browsing & details:** List published events with remaining capacity, Manila time display, and full-event indicators.
- **Attendee registration:** Field validation, duplicate email prevention (`409 Conflict`), concurrency-safe capacity enforcement, and unique ticket code generation.
- **QR ticket confirmation & lookup:** Browser-generated QR SVG (`qrcode.react`) with SVG download, plus ticket retrieval by ticket code and email or Philippine mobile number (`09XXXXXXXXX`) with generic `404` responses for mismatched details.
- **Staff authentication & security:** BCrypt password verification, server-side HttpOnly session cookies, CSRF protection (`X-XSRF-TOKEN`), and protected `/api/staff/**` endpoints.
- **Staff event management & check-in:** Event dashboard with registered/checked-in counts, searchable attendee table, manual ticket-code check-in with `Asia/Manila` event-date validation, duplicate check-in detection returning the original timestamp, and staff audit tracking.

## Known Limitations

- Configured for local development only (Vite proxies `/api` to `http://localhost:8080`; no production deployment or reverse-proxy configuration is included).
- Check-in is restricted to the event's `Asia/Manila` calendar date (the two seeded demo events are scheduled for `2026-12-05` and `2026-12-12`).
- Level 1 supports manual ticket-code entry for check-in; camera-based QR scanning and administrative CRUD are out of scope for Level 1.

## Level 1 Acceptance Checklist

| # | Criterion | Status |
|---|---|---|
| 1 | Public event browsing and event details | PASS |
| 2 | Registration with valid attendee information | PASS |
| 3 | QR ticket confirmation and QR image rendering | PASS |
| 4 | External QR reader confirms QR contains exact ticket code | PASS |
| 5 | Ticket lookup using ticket code + email | PASS |
| 6 | Ticket lookup using ticket code + mobile | PASS |
| 7 | Incorrect lookup credentials show "Ticket not found" without exposing details | PASS |
| 8 | Duplicate registration is rejected | PASS |
| 9 | Invalid email and mobile validation | PASS |
| 10 | Full event displays Full and disables registration | PASS |
| 11 | Staff login and logout | PASS |
| 12 | Unauthenticated users cannot access staff pages | PASS |
| 13 | Staff event selection | PASS |
| 14 | Attendee search and registration totals | PASS |
| 15 | Successful check-in | PASS |
| 16 | Repeated check-in displays original check-in time | PASS |
| 17 | Invalid and wrong-event ticket codes display correct error | PASS |
