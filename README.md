# avante — Event Registration System with QR Check-in

**Tagline:** *Events move forward.* (from the Cebuano word *abante*, meaning to move forward)

**avante** is a web-based event registration and check-in system for free, in-person community and technology events, built for the CubeTech Innovations Software Development Internship Assessment.

**Assessment Level Reached:** Level 2 (with camera QR scanning and last-spot concurrency protection)

## Main Features

### Public Attendee Features
- **Event browsing & details:** View upcoming `PUBLISHED` events in `Asia/Manila` (UTC+8) 12-hour format with venue, description, capacity progress, and remaining spots.
- **Registration & validation:** Register with `fullName`, normalized `email`, and 11-digit Philippine `mobile` (`09XXXXXXXXX`), with duplicate active-email prevention (`409 Conflict`).
- **Waitlist & FIFO position:** Join the waitlist (`WAITLISTED`) on full events without consuming capacity, and view your live 1-based FIFO queue position (`You are #N on the waitlist.`).
- **Digital QR ticket & lookup:** Receive a dynamic ticket pass with a browser-generated QR SVG (`qrcode.react`) and SVG download for `CONFIRMED`/`CHECKED_IN` tickets. Retrieve tickets via `ticketCode` + `email` or `mobile` with generic `404` privacy protection.
- **Self-cancellation & re-registration:** Cancel `CONFIRMED` or `WAITLISTED` tickets; cancelling a `CONFIRMED` registration automatically promotes the earliest `WAITLISTED` attendee (`registered_at ASC, id ASC`) and allows re-registration with that email.

### Staff Features
- **Session authentication:** Sign in at `/staff/login` with server-managed HttpOnly sessions and CSRF protection.
- **Event management:** Create `DRAFT` events, edit details and capacity (prevented from dropping below `CONFIRMED` + `CHECKED_IN` count), publish `DRAFT` events, and close `PUBLISHED` events (blocking new registrations while preserving existing records).
- **Dashboard metrics:** View `Capacity` (`registered / capacity`), `Confirmed`, `Checked in`, `Waitlisted`, `Cancelled`, and `No-shows` (shown only after event start in `Asia/Manila`).
- **Check-in & camera QR scanner:** Check in `CONFIRMED` tickets for today's event (`Asia/Manila`) via manual entry or camera QR scanning (`@zxing/browser`) with duplicate-scan cooldown suppression. Displays distinct outcomes: `Checked in`, `Already checked in` (original timestamp), `On waitlist — not confirmed`, `Cancelled`, and `Invalid ticket`.
- **Attendee management & export:** Search attendees by name or ticket code, undo mistaken check-ins (`CHECKED_IN` -> `CONFIRMED`), cancel `CONFIRMED`/`WAITLISTED` registrations, manually promote the next waitlisted attendee, and export UTF-8 CSV files with formula-injection protection.

## Technology Stack

- **Backend:** Java 21, Spring Boot 4.2.0, Maven Wrapper, Spring Data JPA / Hibernate, PostgreSQL, Flyway, Spring Security
- **Frontend:** React 19.3, TypeScript, Vite 8.4, Tailwind CSS 4.3, React Router 7.18, Fetch API, `qrcode.react` 4.2, `@zxing/browser`, `lucide-react`

## Prerequisites

- **Java 21** (JDK 21)
- **PostgreSQL** (running locally on `localhost:5432`)
- **Node.js and npm**

Maven is included via `backend/event-registration/mvnw.cmd`.

## Database Setup

Create the PostgreSQL database configured in `backend/event-registration/src/main/resources/application.properties`:

```sql
CREATE DATABASE event_registration;
```

## Environment Configuration

1. **Backend (`backend/event-registration/.env`):**
   `application.properties` declares `spring.config.import=optional:file:.env[.properties]`, so Spring Boot automatically imports `backend/event-registration/.env` when run from `backend\event-registration` (OS environment variables also work and take precedence). Create `backend/event-registration/.env` using `backend/event-registration/.env.example` as a template:
   - `DB_USERNAME`: PostgreSQL username (defaults to `postgres` if unset)
   - `DB_PASSWORD`: PostgreSQL password (required)
   - `DEMO_STAFF_PASSWORD`: Local development password for the seeded `demo.staff` account
   - `SESSION_COOKIE_SECURE`: Optional (`false` by default in dev; `true` by default in `prod` profile)

2. **Frontend (`frontend/.env`):**
   Create `frontend/.env` using `frontend/.env.example` as a template:
   - `VITE_API_BASE_URL`: Frontend API base path (defaults to `/api`)
   - `VITE_BACKEND_URL`: Vite dev-server proxy target for `/api` (defaults to `http://localhost:8080`)

## Backend and Frontend Startup (Windows PowerShell)

Run the backend and frontend in separate PowerShell terminals from the repository root:

1. **Backend:**

   ```powershell
   cd backend\event-registration
   .\mvnw.cmd spring-boot:run
   ```

2. **Frontend:**

   ```powershell
   cd frontend
   npm ci
   npm run dev
   ```

## Demo Staff Account

- **Profile:** `DemoDataSeeder` runs in non-`prod` profiles (`@Profile("!prod")`) and idempotently seeds `Cebu Dev Meetup 2026` (`Ayala Center Cebu, Function Room 2`, capacity `30`, `Asia/Manila`), `Cebu Product Builders Night 2026` (capacity `20`, seeded full), and the local `demo.staff` account without overwriting staff edits on restart.
- **Demo login:** Sign in at `/staff/login` with username `demo.staff` and the password configured via `DEMO_STAFF_PASSWORD` in `backend/event-registration/.env` (for local development only).
- **Production provisioning:** When running with `SPRING_PROFILES_ACTIVE=prod`, demo seeding is disabled. Use `InitialStaffProvisioner` by setting `PROVISION_STAFF_ENABLED=true`, `PROVISION_STAFF_NAME`, `PROVISION_STAFF_USERNAME`, and `PROVISION_STAFF_PASSWORD` (minimum 12 characters) for a one-time administrative run, then disable `PROVISION_STAFF_ENABLED`.

## Application URLs and Routes

- **Frontend (Vite dev server):** `http://localhost:5173`
- **Backend API:** `http://localhost:8080` (proxied at `/api` from `http://localhost:5173/api`)
- **Health endpoint:** `http://localhost:8080/actuator/health`

### Frontend Routes
- `/` — Public published events list
- `/events/:eventId` — Event details, highlights, and registration/waitlist entry
- `/events/:eventId/register` — Registration or waitlist form
- `/tickets/confirmation` — Dynamic ticket pass, QR code, and cancellation
- `/tickets/lookup` — Ticket retrieval by code + email or mobile
- `/staff/login` — Staff sign-in
- `/staff` — Staff event dashboard and event creation/editing
- `/staff/events/:eventId` — Staff manual + camera QR check-in
- `/staff/events/:eventId/attendees` — Searchable attendee table, cancel/promote/undo, CSV export

## API Endpoint Overview

| Method | Path | Access | Purpose |
|---|---|---|---|
| `GET` | `/actuator/health` | Public | Health check |
| `GET` | `/api/auth/csrf` | Public | Issue CSRF token and `XSRF-TOKEN` cookie |
| `GET` | `/api/events` | Public | List upcoming `PUBLISHED` events |
| `GET` | `/api/events/{eventId}` | Public | Get `PUBLISHED` event details |
| `POST` | `/api/events/{eventId}/registrations` | Public + CSRF | Register for an open event (`409` if full) |
| `POST` | `/api/events/{eventId}/waitlist` | Public + CSRF | Join waitlist (`WAITLISTED`) or confirm if open |
| `POST` | `/api/tickets/lookup` | Public + CSRF | Retrieve ticket by code + email or mobile |
| `POST` | `/api/tickets/cancel` | Public + CSRF | Cancel `CONFIRMED`/`WAITLISTED` ticket and promote FIFO |
| `POST` | `/api/auth/login` | Public + CSRF | Authenticate staff and start session |
| `GET` | `/api/auth/me` | Authenticated | Get authenticated staff profile |
| `POST` | `/api/auth/logout` | Authenticated + CSRF | Invalidate staff session |
| `GET` | `/api/staff/events` | `ROLE_STAFF` | List all events with six dashboard metrics |
| `POST` | `/api/staff/events` | `ROLE_STAFF` + CSRF | Create `DRAFT` event |
| `PUT` | `/api/staff/events/{eventId}` | `ROLE_STAFF` + CSRF | Update event details and capacity |
| `POST` | `/api/staff/events/{eventId}/publish` | `ROLE_STAFF` + CSRF | Publish `DRAFT` event |
| `POST` | `/api/staff/events/{eventId}/close` | `ROLE_STAFF` + CSRF | Close `PUBLISHED` event |
| `GET` | `/api/staff/events/{eventId}/registrations` | `ROLE_STAFF` | List/search registrations and totals |
| `GET` | `/api/staff/events/{eventId}/registrations/export` | `ROLE_STAFF` | Export UTF-8 CSV attendee list |
| `POST` | `/api/staff/events/{eventId}/registrations/{registrationId}/cancel` | `ROLE_STAFF` + CSRF | Staff-cancel `CONFIRMED`/`WAITLISTED` registration |
| `POST` | `/api/staff/events/{eventId}/waitlist/promote` | `ROLE_STAFF` + CSRF | Manually promote earliest `WAITLISTED` attendee |
| `POST` | `/api/staff/events/{eventId}/check-ins` | `ROLE_STAFF` + CSRF | Check in `CONFIRMED` ticket for today's event |
| `POST` | `/api/staff/events/{eventId}/check-ins/undo` | `ROLE_STAFF` + CSRF | Revert `CHECKED_IN` registration to `CONFIRMED` |

## Architecture and Project Structure

- **Backend:** Layered Spring Boot REST API (`controller` -> `service` -> Spring Data JPA `repository` -> PostgreSQL), Flyway schema migrations, and Spring Security filter chain (`anyRequest().denyAll()` default-deny, `BCryptPasswordEncoder`, HttpOnly/SameSite session cookies, `X-XSRF-TOKEN` CSRF validation, pessimistic event/registration locking).
- **Frontend:** React SPA communicating with `/api` via Fetch (`credentials: 'include'`, in-memory CSRF token).

```text
Event-Registration-System/
├── backend/event-registration/
│   ├── src/main/java/com/cubetech/eventregistration/
│   │   ├── checkin/        # Check-in & undo check-in
│   │   ├── common/         # Error handling & Asia/Manila time helpers
│   │   ├── config/         # Security, CSRF, DemoDataSeeder, InitialStaffProvisioner
│   │   ├── event/          # Public event queries & Event entity
│   │   ├── registration/   # Registration, waitlist, capacity locking
│   │   ├── staff/          # Staff auth, event management, metrics, CSV export
│   │   └── ticket/         # Ticket lookup & attendee cancellation
│   ├── src/main/resources/
│   │   ├── application.properties
│   │   ├── application-prod.properties
│   │   └── db/migration/   # V1__create_initial_schema.sql, V2__level2_lifecycle_and_waitlist.sql
│   └── src/test/java/      # Integration & config tests
├── frontend/
│   ├── public/
│   │   ├── assets/branding/ # avante-logo.svg, avante-favicon.svg, avante-ticket.svg
│   │   └── images/          # Illustrative event cover SVGs
│   └── src/                 # API client, auth context, components, pages, Vitest tests
├── docs/                    # Assessment specifications
└── README.md
```

## Database Entities and Relationships

Managed by Flyway (`V1__create_initial_schema.sql` and `V2__level2_lifecycle_and_waitlist.sql`):

- **`events`:** `id`, `title`, `description`, `venue`, `starts_at`, `ends_at`, `capacity` (`> 0`), `status` (`DRAFT` | `PUBLISHED` | `CLOSED`), `created_at`, `updated_at` (`ends_at > starts_at`).
- **`staff_users`:** `id`, `name`, `username` (unique), `password_hash` (BCrypt), `role` (`STAFF`), `created_at`.
- **`registrations`:** `id`, `event_id` (FK -> `events.id`), `full_name`, `email` (lowercase), `mobile` (`^09[0-9]{9}$`), `ticket_code` (unique), `status` (`CONFIRMED` | `CHECKED_IN` | `WAITLISTED` | `CANCELLED`), `registered_at`, `checked_in_at`, `checked_in_by` (FK -> `staff_users.id`). Uses a partial unique index on `(event_id, email)` for active statuses (`CONFIRMED`, `CHECKED_IN`, `WAITLISTED`) and a FIFO waitlist index on `(event_id, registered_at, id)`.

## Running Tests

- **Backend:** `cd backend\event-registration; .\mvnw.cmd test`
- **Frontend:** `cd frontend; npm test; npm run lint; npm run build`

### Current Automated Test Results
- **Backend (`.\mvnw.cmd test`):** Verified with Maven/JUnit against PostgreSQL (Flyway V1–V4).
- **Frontend (`npm test`, `npm run lint`, `npm run build`):** Verified with Vitest, `oxlint`, `tsc -b`, and Vite production build.

## Production Deployment Readiness

The application is configured for production deployment behind HTTPS and a reverse proxy, but has **not** been deployed to a live hosting provider yet.

### Required Environment Variables
- **Database:** `DB_URL` (e.g., `jdbc:postgresql://<host>:5432/<db>`), `DB_USERNAME`, `DB_PASSWORD` (required).
- **HTTPS, Proxy & Cookies:** `SESSION_COOKIE_SECURE` (`true` in `prod`), `SESSION_COOKIE_SAME_SITE` (`lax`), `SERVER_FORWARD_HEADERS_STRATEGY` (`framework` in `prod`), `RATE_LIMIT_TRUST_FORWARDED_FOR` (`false` by default).
- **CORS:** `APP_CORS_ALLOWED_ORIGINS` (comma-separated explicit frontend origins; never `*`).
- **Initial Organizer Provisioning:** `PROVISION_STAFF_ENABLED=true`, `PROVISION_STAFF_NAME`, `PROVISION_STAFF_USERNAME`, `PROVISION_STAFF_PASSWORD`, `PROVISION_STAFF_ROLE=ORGANIZER` (set for first boot, then disable `PROVISION_STAFF_ENABLED=false`).
- **Mailtrap Email API Notifications (optional, disabled by default):**
  - `MAILTRAP_ENABLED`: Set to `true` to enable outbound emails (`false` by default).
  - `MAILTRAP_API_TOKEN`: Server-side Mailtrap API Bearer token (required when `MAILTRAP_ENABLED=true`).
  - `MAILTRAP_SENDER_EMAIL`: Verified sender email address (required when `MAILTRAP_ENABLED=true`).
  - `MAILTRAP_SENDER_NAME`: Sender display name (defaults to `avante`).
  - `MAILTRAP_SANDBOX`: Set to `true` for Mailtrap Email Testing Sandbox (`https://sandbox.api.mailtrap.io/api/send/{inbox_id}`), or `false` for live sending (`https://send.api.mailtrap.io/api/send`).
  - `MAILTRAP_INBOX_ID`: Required when `MAILTRAP_SANDBOX=true`; not required in live mode.
  - `APP_FRONTEND_BASE_URL`: Optional public frontend origin (e.g., `https://events.example.com`) used to include `Retrieve Ticket` links (`/tickets/lookup`) in confirmation, waitlist, and promotion emails.
  - *Sandbox setup:* Set `MAILTRAP_ENABLED=true`, `MAILTRAP_SANDBOX=true`, `MAILTRAP_INBOX_ID=<your-sandbox-inbox-id>`, `MAILTRAP_API_TOKEN=<your-sandbox-token>`, and `MAILTRAP_SENDER_EMAIL=no-reply@example.com`.
  - *Switch to live sending:* Set `MAILTRAP_SANDBOX=false`, `MAILTRAP_API_TOKEN=<your-live-sending-token>`, and `MAILTRAP_SENDER_EMAIL=<your-verified-domain-sender>` (leave `MAILTRAP_INBOX_ID` empty).

### Infrastructure & Runtime Assumptions
- **PostgreSQL & Migrations:** Provision PostgreSQL and create the target database. Flyway (`V1`–`V4`) runs automatically on startup with `spring.jpa.hibernate.ddl-auto=validate` and never performs destructive resets.
- **Backend Production Profile:** Run with `--spring.profiles.active=prod` so `DemoDataSeeder` is excluded, `Secure` session cookies are enabled, and `server.forward-headers-strategy=framework` is active.
- **Frontend Production Build & Vercel Proxy:** Build static assets via `cd frontend; npm ci; npm run build` (Vercel root directory: `frontend`). [frontend/vercel.json](frontend/vercel.json) provides SPA fallback to `/index.html` and a same-origin `/api/:path*` rewrite—replace `YOUR_RENDER_BACKEND.onrender.com` with your Render service hostname before deploying.
- **Render Backend (Docker) & Managed PostgreSQL:** Deploy [backend/event-registration/Dockerfile](backend/event-registration/Dockerfile) with Render root directory `backend/event-registration`. Convert Render's PostgreSQL URL into a JDBC URL (`DB_URL=jdbc:postgresql://<host>:5432/<db>`), set `DB_USERNAME` and `DB_PASSWORD`, set `APP_FRONTEND_BASE_URL` to your Vercel HTTPS URL, and set `APP_CORS_ALLOWED_ORIGINS` to your Vercel HTTPS origin if any direct cross-origin requests occur.
- **HTTPS & Trusted Proxy:** Forwarded-header support (`SERVER_FORWARD_HEADERS_STRATEGY=framework`) and `RATE_LIMIT_TRUST_FORWARDED_FOR=true` are safe **only** behind a trusted reverse proxy that terminates TLS and strips or overwrites client-supplied `X-Forwarded-*` headers.
- **Rate Limiting:** Enabled by default with in-memory fixed-window buckets per endpoint and client IP (`login`: 10/60s, `tickets/lookup`: 30/60s, `tickets/cancel`: 10/60s, `check-ins`: 60/60s); single-instance only.

### Production Verification Checklist (Post-Deploy)
1. Confirm `/actuator/health` returns `200 UP` over HTTPS.
2. Confirm Flyway `V1`–`V4` applied cleanly and demo accounts (`demo.staff`) do not exist.
3. Sign in with the provisioned `ORGANIZER` account and verify `Set-Cookie` carries `HttpOnly`, `Secure`, and `SameSite=Lax`.
4. Verify `/staff/audit-logs` is accessible to `ORGANIZER` and returns `403` for `DOOR_STAFF`.
5. If Mailtrap is enabled, trigger a test registration and confirm email delivery without ticket codes in the message body.

## Known Limitations & Pending Manual Verification

- **Deployment:** Production configuration is verified in automated tests, but live cloud/VPS hosting, DNS, TLS certificates, and external Mailtrap API delivery require a target hosting provider.
- **Email notification deduplication:** `NotificationService` deduplicates `(registrationId, type)` in-memory (`ConcurrentHashMap`, capped at 10,000 entries per JVM instance) and resets on restart; Mailtrap delivery runs `AFTER_COMMIT` so HTTP/network failures are logged (`WARN`) without rolling back registration or cancellation transactions.
- **Local runtime:** `Poppins` loads from Google Fonts (`fonts.googleapis.com`), falling back to `'Segoe UI', sans-serif` offline.
- **Pending manual browser & device checks:**
  1. Full browser walkthrough of public registration and ticket lookup.
  2. Waitlist position display and attendee cancellation.
  3. Staff cancellation and manual waitlist promotion.
  4. Event creation, editing, publishing, and closing.
  5. Check-in, undo check-in, and dashboard metric refresh.
  6. CSV export opened in spreadsheet software.
  7. Live camera permission, QR decoding, scanner start/stop, and camera-track cleanup.

## Assessment Acceptance Checklist

| Level | Requirement | Automated Verification | Manual Browser / Device Status |
|---|---|---|---|
| Level 1 | Public event list, `Cebu Dev Meetup 2026` (cap. 30), full seeded event | PASS (`PublicApiIntegrationTests`, `DemoDataSeederTests`) | PASS (verified at Level 1 sign-off) |
| Level 1 | Registration validation, duplicate active email block, QR ticket & lookup | PASS (`PublicApiIntegrationTests`) | PASS (verified at Level 1 sign-off) |
| Level 1 | Staff login, route protection, check-in outcomes, attendee search/totals | PASS (`StaffAuthenticationIntegrationTests`, `CheckInIntegrationTests`) | PASS (verified at Level 1 sign-off) |
| Level 2 | Staff event create (`DRAFT`), edit, capacity guard, publish, close | PASS (`Level2StaffManagementAndExportIntegrationTests`) | Pending manual check |
| Level 2 | Full-event waitlist, `#N` FIFO position, attendee cancel & auto-promotion | PASS (`Level2CancellationAndWaitlistIntegrationTests`, `TicketPass.test.tsx`) | Pending manual check |
| Level 2 | Staff cancel, manual promote, `WAITLISTED`/`CANCELLED` scan messages | PASS (`Level2StaffRegistrationManagementIntegrationTests`, `CheckInIntegrationTests`) | Pending manual check |
| Level 2 | Undo check-in, six dashboard metrics, UTF-8 CSV export | PASS (`Level2DashboardMetricsIntegrationTests`, `Level2StaffManagementAndExportIntegrationTests`, `StaffEventMetrics.test.tsx`) | Pending manual check |
| Level 2+ | Camera QR scanning (`@zxing/browser`) & duplicate-scan cooldown | PASS (`QrScanner.test.ts` helper tests) | Pending real camera check |
