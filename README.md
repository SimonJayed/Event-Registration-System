# avante

_Events move forward._ From the Cebuano _abante_, "to move forward".

A web app for free, in-person community and tech events: registration, QR tickets, waitlists, and door check-in. Built for the CubeTech Innovations Software Development Internship Assessment.

## At a glance

|                |                                                                                                                                      |
| -------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| **Level**      | **Level 3 (Verified).** All Level 1, Level 2, and Level 3 manual and automated acceptance checks passed on the deployed application. |
| **Live app**   | https://avantevent.vercel.app                                                                                                        |
| **Demo video** | [ADD LINK]                                                                                                                           |
| **Stack**      | Java 21, Spring Boot, PostgreSQL, React, TypeScript                                                                                  |

> Free Render hosting may take a few seconds to respond after inactivity.

## Contents

1. [Features](#features)
2. [Tech stack](#tech-stack)
3. [Local setup](#local-setup)
4. [Seed data and staff accounts](#seed-data-and-staff-accounts)
5. [Data model](#data-model)
6. [Concurrency and security](#concurrency-and-security)
7. [Tests](#tests)
8. [Acceptance checklist](#acceptance-checklist)
9. [Known limitations](#known-limitations)
10. [Deployment](#deployment)

## Features

### Level 1: Core

- Event list and details with live capacity in Cebu time (`Asia/Manila`, UTC+8)
- Registration with validation (name, email, `09XXXXXXXXX` mobile) and duplicate blocking
- QR ticket with lookup by ticket code + email or mobile
- Staff sign-in with server-side route protection
- Check-in by ticket code with clear status outcomes
- Attendee list with search and totals

### Level 2: Event operations

- Create, edit, publish, close, and reopen events with capacity and time validation
- Waitlist with queue position; manual and automatic first-in, first-out promotion
- Cancellation by attendee or staff
- Dashboard metrics, UTF-8 CSV export, and undo check-in

### Level 3: Advanced

| Item                | Implementation                                                    |
| ------------------- | ----------------------------------------------------------------- |
| Camera scanning     | `@zxing/browser`, with manual ticket-code entry as fallback       |
| Race conditions     | Server-side pessimistic locking on registration and check-in      |
| Secure QR content   | Non-guessable 12-character ticket codes and per-IP rate limiting  |
| Email               | Mailtrap REST API: confirmed, waitlisted, promoted, and cancelled |
| Roles and audit log | `ORGANIZER` and `DOOR_STAFF` RBAC; filterable audit log           |
| Deployment          | Vercel frontend + Render Docker backend over HTTPS                |

### Extras

Bulk check-in and attendee CSV export, organizer-managed staff accounts, and filterable audit logs.

## Tech stack

- **Backend:** Java 21, Spring Boot 4.2.0, Maven Wrapper, Spring Data JPA / Hibernate, PostgreSQL, Flyway, Spring Security, `RestClient`
- **Frontend:** React 19.3, TypeScript, Vite 8.4, Tailwind CSS 4.3, React Router 7.18, `qrcode.react` 4.2, `@zxing/browser`, `lucide-react`

## Local setup

### Prerequisites

- **Java 21** (JDK 21), **PostgreSQL** (`localhost:5432`), and **Node.js / npm**

### 1. Database & Environment Variables

Create the local database:

```sql
CREATE DATABASE event_registration;
```

Copy `backend/event-registration/.env.example` to `backend/event-registration/.env` and set `DB_URL` (`jdbc:postgresql://localhost:5432/event_registration`), `DB_USERNAME`, `DB_PASSWORD`, and `DEMO_STAFF_PASSWORD`. Copy `frontend/.env.example` to `frontend/.env` (`VITE_API_BASE_URL=/api`, `VITE_BACKEND_URL=http://localhost:8080`).

### 2. Run Locally (Windows PowerShell)

```powershell
# Terminal 1 — Backend
cd backend\event-registration
.\mvnw.cmd spring-boot:run

# Terminal 2 — Frontend (http://localhost:5173)
cd frontend
npm ci
npm run dev
```

## Seed data and staff accounts

- **`DemoDataSeeder` (Local Development — `@Profile("!prod")`):** Runs automatically in non-`prod` profiles. Idempotently seeds `Cebu Dev Meetup 2026` (capacity `30`), `Cebu Product Builders Night 2026` (capacity `20`, full), additional sample events, and local demo staff accounts (`demo.staff` and `demo.door`, using `DEMO_STAFF_PASSWORD` from `backend/event-registration/.env`) without overwriting existing records.
- **`ProductionDemoDataSeeder` (Production — `@Profile("prod")`):** Disabled by default (`DEMO_SEED_ENABLED=false`). When explicitly set to `DEMO_SEED_ENABLED=true`, idempotently seeds `Cebu Dev Meetup 2026` (`Ayala Center Cebu Function Room 2`, capacity `30`), `Cebu Product Builders Night 2026` (full + waitlisted), and `Cebu Food & Culture Night` without overwriting existing records, creating fake check-ins/audit logs, or triggering Mailtrap emails. Disable `DEMO_SEED_ENABLED=false` after seeding.
- **Initial Production Organizer Provisioning (`InitialStaffProvisioner`):** In `prod`, demo staff accounts are never seeded. Provision the initial `ORGANIZER` account by setting `PROVISION_STAFF_ENABLED=true`, `PROVISION_STAFF_NAME`, `PROVISION_STAFF_USERNAME`, `PROVISION_STAFF_PASSWORD` (12+ characters), and `PROVISION_STAFF_ROLE=ORGANIZER` for the first boot, then set `PROVISION_STAFF_ENABLED=false`. Additional staff accounts can be created in the `Staff` tab.

## Data model

Managed by Flyway migrations `V1`–`V5`.

| Table           | Columns                                                                                                                                                                                      |
| --------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `events`        | `id`, `title`, `description`, `venue`, `starts_at`, `ends_at`, `capacity`, `status` (`DRAFT`, `PUBLISHED`, `CLOSED`), `created_at`, `updated_at`                                             |
| `staff_users`   | `id`, `name`, `username` (unique), `password_hash` (BCrypt), `role` (`ORGANIZER`, `DOOR_STAFF`), `password_change_required`, `password_updated_at`, `created_at`                             |
| `registrations` | `id`, `event_id`, `full_name`, `email`, `mobile`, `ticket_code` (unique), `status` (`CONFIRMED`, `CHECKED_IN`, `WAITLISTED`, `CANCELLED`), `registered_at`, `checked_in_at`, `checked_in_by` |
| `audit_logs`    | `id`, `staff_user_id`, `action`, `target_type`, `target_id`, `details`, `created_at`                                                                                                         |

## Concurrency and security

**Last spot:** `RegistrationService` runs inside a `@Transactional` boundary and acquires a `PESSIMISTIC_WRITE` row lock on the `events` row (`EventRepository.findByIdAndStatusForUpdate`) before counting `CONFIRMED` + `CHECKED_IN` registrations; the second concurrent request waits for the first transaction to commit, sees capacity reached, and receives `409 Conflict` (`EVENT_FULL`, or joins as `WAITLISTED` via `/waitlist`).

**Simultaneous check-in:** `CheckInService.checkIn` runs inside a `@Transactional` boundary and acquires a `PESSIMISTIC_WRITE` row lock on the `registrations` row (`RegistrationRepository.findByEventIdAndTicketCodeForUpdate`); the second concurrent scan waits for the first commit, sees status `CHECKED_IN`, and returns `ALREADY_CHECKED_IN` with the first check-in timestamp.

**Ticket codes:** Generated with `java.security.SecureRandom` as 12-character codes from a 32-character unambiguous alphanumeric alphabet (`ABCDEFGHJKLMNPQRSTUVWXYZ23456789`, excluding `0`, `O`, `1`, `I`).

**Access:** `HttpOnly` session cookies (`SameSite=Lax`, `Secure` in `prod`), CSRF protection (`X-XSRF-TOKEN`), server-side role checks, BCrypt password hashes, and in-memory rate limiting.

## Tests

- **Backend:** `cd backend\event-registration; .\mvnw.cmd test`
- **Frontend:** `cd frontend; npm test; npm run lint; npm run build`

## Acceptance checklist

Statuses: `Passed` | `Implemented but not manually verified` | `Not implemented`

### Level 1

| #   | Check                                                                                     | Result |
| --- | ----------------------------------------------------------------------------------------- | ------ |
| 1   | Register for Cebu Dev Meetup 2026 on a phone-sized screen and see a ticket with a QR code | Passed |
| 2   | Scan the QR with a phone QR app: same ticket code                                         | Passed |
| 3   | Refresh, then find the ticket with ticket code + email                                    | Passed |
| 4   | Wrong code or email shows "Ticket not found" and no details                               | Passed |
| 5   | Same email twice for one event: second attempt blocked                                    | Passed |
| 6   | Bad email and 10-digit mobile both show errors                                            | Passed |
| 7   | Seeded full event shows "Full" with Register disabled                                     | Passed |
| 8   | Staff page while signed out redirects to sign-in                                          | Passed |
| 9   | Valid ticket: green "Checked in" with name                                                | Passed |
| 10  | Same ticket again: yellow "Already checked in" with first time                            | Passed |
| 11  | Made-up code and other event's code: "Invalid ticket"                                     | Passed |
| 12  | Attendee list shows correct registered and checked-in totals                              | Passed |

### Level 2

| #   | Check                                                                                                              | Result |
| --- | ------------------------------------------------------------------------------------------------------------------ | ------ |
| 1   | Create a draft event as Organizer (hidden from public list), then publish it (visible to attendees)                | Passed |
| 2   | End time earlier than start time is blocked by validation                                                          | Passed |
| 3   | Lowering capacity below confirmed/checked-in count is rejected                                                     | Passed |
| 4   | Fill an event to capacity and register another attendee: enters waitlist with correct position                     | Passed |
| 5   | Scan a waitlisted attendee's QR code: check-in rejected with waitlist status                                       | Passed |
| 6   | Cancel a confirmed registration: one spot becomes available                                                        | Passed |
| 7   | First waitlisted attendee is promoted automatically and receives notification                                      | Passed |
| 8   | Cancelling a checked-in registration is blocked                                                                    | Passed |
| 9   | Undo check-in as Organizer: returns to eligible state and action is recorded                                       | Passed |
| 10  | Compare dashboard metrics against attendee list; export attendee CSV and verify in Excel (headers, encoding, data) | Passed |

### Level 3

| #   | Check                                                                                                | Result |
| --- | ---------------------------------------------------------------------------------------------------- | ------ |
| 1   | Camera scan from another phone: correct result, then ready for next                                  | Passed |
| 2   | Two browsers take the last spot at once: only one gets it                                            | Passed |
| 3   | Two devices check in one ticket at once: only one "Checked in"                                       | Passed |
| 4   | Guessed or edited ticket code is never valid                                                         | Passed |
| 5   | Registration, waitlist, cancellation, and promotion emails arrive with working Retrieve Ticket links | Passed |
| 6   | Door staff cannot create or edit events; Organizer can                                               | Passed |
| 7   | Deployed link works on a phone over HTTPS, including camera                                          | Passed |

## Known limitations

- **Temporary Render PostgreSQL plan:** The free Render PostgreSQL database expires on **January 5, 2027** unless upgraded or migrated to a persistent plan.
- **In-memory rate limiting & email deduplication:** `InMemoryRateLimiter` and `NotificationService` deduplication (`ConcurrentHashMap`, 10,000-key cap) are single-instance in-memory and reset on JVM restart.
- **Mailtrap Sandbox quota:** The current deployment uses Mailtrap Sandbox, which has monthly testing limits. Email delivery may be temporarily unavailable when the quota is exhausted.
- **Render free-tier spin-down:** Free web services may incur a cold-start delay after inactivity.

## Deployment

> **Render PostgreSQL Expiration Notice:** The current Render Managed PostgreSQL database is on a plan with a **30-day expiration period** starting **December 6, 2026** (expected expiration date: **January 5, 2027**). Only the database hosting plan has this limitation (the application itself does not expire), but after expiration the deployed database and its stored records may become unavailable. Upgrade or migrate the database to a persistent PostgreSQL plan before January 5, 2027 if continued availability is required.

- **Frontend (Vercel):** Deployed from `frontend` at `https://avantevent.vercel.app`. [frontend/vercel.json](frontend/vercel.json) configures SPA fallback to `/index.html` and a **same-origin `/api/:path*` proxy** forwarding requests to the Render backend (`https://event-registration-system-ahqd.onrender.com/api/:path*`), allowing `HttpOnly; Secure; SameSite=Lax` session and CSRF cookies to work on the same origin.
- **Backend (Render Docker):** Deployed from [backend/event-registration/Dockerfile](backend/event-registration/Dockerfile) (root directory `backend/event-registration`, `prod` profile active). Set `DB_URL` (`jdbc:postgresql://<host>:5432/<db>`), `DB_USERNAME`, `DB_PASSWORD`, `APP_FRONTEND_BASE_URL` (`https://avantevent.vercel.app`), and `APP_CORS_ALLOWED_ORIGINS` (`https://avantevent.vercel.app`). Health check: `GET /actuator/health`.
- **Mailtrap Email API:** Set `MAILTRAP_ENABLED=true`, `MAILTRAP_API_TOKEN`, `MAILTRAP_SENDER_EMAIL`, `MAILTRAP_SENDER_NAME`, `MAILTRAP_SANDBOX` (`true` with `MAILTRAP_INBOX_ID` for Sandbox; `false` for Live), and `APP_FRONTEND_BASE_URL`.
