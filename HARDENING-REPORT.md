# CogOnline — System Implementation & Hardening Report

**Project:** CogOnline — Barangay Santa Elena Resident E-Services Portal
**Scope:** Increment 3 (photo upload, resident management, payment confirmation) + hardening of Increments 1–2
**Status:** Implemented in the existing codebase; frontend build ✅ and backend test suite ✅ verified.

---

## 1. Executive Summary

CogOnline is a barangay e-services portal where residents register, request certificates, pay
the fee (e-wallet or walk-in cash), and track progress, while administrators process the queue and
manage resident accounts. This increment extended the **existing** project rather than replacing it:
all prior accounts, records, authentication and branding were preserved.

What was delivered in this pass:

- A single reusable **green sidebar workspace shell** (`WorkspaceShell`) applied to every
  authenticated page, matching the supplied UI mockups while keeping the **CogOnline** brand.
- **Admin Resident Management** page (search, status filter, pagination, detail drawer, inline edit,
  activate/deactivate).
- **Real** admin dashboard statistics read from the database (no mock numbers).
- Complete **payment confirmation** flow: resident submits an e-wallet reference (GCash/Maya) or
  chooses walk-in cash; only an administrator can confirm payment.
- **Supabase Storage profile photos** (private bucket + short-lived signed URLs) across Resident
  Dashboard, Edit Profile, Request Detail and Resident Management.
- Fixes for the four outstanding issues (**ISS-01 … ISS-04**) from the Increment-2 Completion Report.
- Hardened security (CORS allow-list, JWT revocation, role enforcement, DTO-only responses),
  consistent JSON error handling, and a **28-test** automated backend suite (all passing).

No table was dropped and no existing row was deleted. All schema changes are additive and idempotent.

---

## 2. Architecture & Technology Stack

| Layer | Technology |
|-------|-----------|
| Frontend | React 19, Vite 6, plain JavaScript, React Router 7, Axios, hand-written CSS design system |
| Backend | Java 21 target, Spring Boot 3.3.5, Spring Security (web), Spring JDBC `JdbcTemplate`, Maven |
| Data | Supabase PostgreSQL (session pooler); schema in `sql/schema.sql`, applied automatically at startup (no JPA/Hibernate) |
| Object storage | Supabase Storage (private `resident-photos` bucket, signed URLs) |
| Auth | Stateless JWT (JJWT 0.12.6 / HS256) with a `jti` claim for revocation; BCrypt password hashing |

Frontend structure: `src/features/**` (auth, requests, admin), `src/dashboard/**`,
`src/shared/**` (shell, 404), `src/components/UI/**`, and a single API client `src/lib/api.js`.
Routing is a small custom hash-free router in `src/App.jsx` driven by `sessionStorage` role.

Backend structure: `controller` → `service` → `repository` (`JdbcTemplate`), with `dto` records
(never entities returned), `security` (JWT filter, CORS, entry points), and
`exception/GlobalExceptionHandler`.

---

## 3. Database & Data Integrity

Schema file: `backend/sql/schema.sql` (safe to re-run). Additive migration:
`backend/sql/migration-increment3.sql`.

The same `schema.sql` is shipped on the classpath (`backend/pom.xml` maps the `sql/`
directory as a resource) and is applied on every startup by
`com.barangay.config.SchemaInitializer` (the built-in `spring.sql.init` is set to
`never` so a single component owns schema application). Because every statement is
idempotent this both provisions a fresh database and migrates an older one without
any manual step; it can still be pasted into the Supabase SQL editor if you prefer
to migrate by hand.

`SchemaInitializer` also makes startup resilient to a database that still contains an
older, incompatible table of the same name (for example the previous "ServiLine"
design). Its recovery is layered and non-destructive: it runs the schema; if that
fails it ensures the managed tables have an auto-generated `id`; if it still fails it
moves the incompatible tables aside (renamed to `<name>_legacy_<timestamp>` and
relocated to a separate `legacy` schema — rows preserved, nothing dropped) and runs
the schema again. Relocating the table also moves its indexes out of `public`, which
is required so the retried `create index if not exists` statements run for real. A
legacy table can therefore never prevent the application from booting.

Key guarantees:

- **Additive-only.** `create table if not exists` / `add column if not exists` everywhere; nothing is
  dropped. Existing accounts and records are untouched.
- **Constraints.** `requests_status_chk` /
  `requests_payment_status_chk` / `requests_fee_chk`; unique indexes on
  `users(lower(username))`, `users(lower(email))`, `users(phone)`; foreign keys with
  `on delete restrict/cascade/set null` as appropriate.
- **Duplicate-request guard.** Partial unique index `requests_open_dup_uq` on
  `(user_id, document_type_id) where status in ('SUBMITTED','UNDER_REVIEW','APPROVED')`.
- **Indexes.** `idx_requests_user`, `idx_requests_status`, `idx_requests_created`,
  `idx_rsh_request`, `idx_prt_expires_at`, `idx_revoked_expires`, etc.
- **Photo metadata only in Postgres.** `users.photo_path`, `users.photo_mime`,
  `users.photo_updated_at` store the object path/MIME — never the image bytes.
- **Token invalidation hook.** `users.token_valid_after` rejects any JWT issued before a
  password change/reset.
- **Transactions.** `@Transactional` on multi-step service operations
  (profile update, request creation, status update, payment, activation).
- **RLS.** Row Level Security is enabled on all public tables; the Java backend connects as the
  `postgres` role which bypasses RLS, blocking Supabase's public REST API from reading them.

The `document_types` catalog is seeded idempotently (`on conflict (code) do nothing`).

---

## 4. Backend Services — API, Workflow, Validation & Error Handling

### Request workflow
`SUBMITTED → UNDER_REVIEW → APPROVED → READY_FOR_PICKUP`, plus `REJECTED`. Transitions are validated
server-side (`RequestStatus.canTransitionTo`); only `ADMIN` users may process requests. Invalid
transitions return **409 `INVALID_STATUS_TRANSITION`**; rejection without remarks returns
**400 `REMARKS_REQUIRED`**; approving a fee-based request before payment returns **409
`PAYMENT_REQUIRED`**.

### Payment (walk-in + e-wallet)
`PaymentMethodResponse` advertises **GCash**, **Maya** (require a reference number) and **Cash**
(walk-in, no reference). The resident submits a method + reference via
`POST /api/requests/{id}/payment`; only an administrator can confirm it via
`POST /api/requests/{id}/confirm-payment`. Guards: `PAYMENT_NOT_REQUIRED`,
`PAYMENT_ALREADY_SUBMITTED`, `INVALID_PAYMENT_METHOD`, `PAYMENT_REFERENCE_REQUIRED`.

### Validation & error handling
- Bean Validation (`jakarta.validation`) on all request DTOs; business rules enforced in services
  (`PasswordPolicy`, `AdminResidentService`, `DocumentRequestService`).
- `GlobalExceptionHandler` (`@RestControllerAdvice`) returns a small, consistent JSON body
  (`{"message": "...", "errors": {...}}`) with correct HTTP statuses: **400 / 401 / 403 / 404 / 409 /
  500 / 405 / 413**. Stack traces, SQL, password hashes and secrets are never returned; the catch-all
  logs the real cause server-side and returns `INTERNAL_ERROR`.
- `DuplicateKeyException` is mapped back to `EMAIL_EXISTS` / `PHONE_EXISTS` / `USERNAME_EXISTS` /
  `DUPLICATE_ACTIVE_REQUEST` as a race-condition safety net.

### Resident management (admin)
`AdminResidentService` powers `GET /api/admin/stats`, `GET /api/admin/residents` (paged, searchable,
status-filterable, `MAX_PAGE_SIZE = 100`), `GET /api/admin/residents/{id}` (with request history),
`PUT /api/admin/residents/{id}` and `PATCH /api/admin/residents/{id}/active`. Deactivating one's own
admin account is blocked (**403 `CANNOT_MODIFY_OWN_ACCOUNT`**); non-resident targets return
**404 `RESIDENT_NOT_FOUND`**.

### ISS fixes
- **ISS-01** — unrealistic birth years and wrong date display fixed: `PasswordPolicy.validateDob`
  rejects future / pre-1900 dates (**400 `INVALID_DOB`**); DOB is stored as `LocalDate` and rendered
  through a consistent formatter (no timezone shift).
- **ISS-02** — new **Change Password** page + `POST /api/auth/change-password` for both roles
  (BCrypt, current-password check, strength rules, mismatch detection).
- **ISS-03** — reset token is never returned on screen: `forgotPassword` returns
  `ForgotPasswordResponse(message, delivery, expiresInMinutes, expiresAt)` with
  the code delivered out-of-band by the notification gateway (or logged server-side when unconfigured).
- **ISS-04** — logout revokes the presented JWT: `POST /api/auth/logout` records the token's `jti`
  in `revoked_tokens`; the JWT filter rejects revoked tokens before expiry.

---

## 5. Security Hardening

- **Endpoint protection.** `SecurityConfig` permits only the auth endpoints
  (`register`, `login`, `logout`, `forgot-password`, `reset-password`, reset-validate) + `OPTIONS`;
  `/api/admin/**` requires `ROLE_ADMIN`; every other `/api/**` route requires a valid token.
  Services additionally call `auth.requireAdmin` / ownership checks (defence in depth).
- **IDOR prevention.** `DocumentRequestService.get` returns a request only to its owner or an admin,
  else **404 `REQUEST_NOT_FOUND`** (verified by a test).
- **Passwords.** BCrypt hashing; password policy enforces 8–72 chars with upper/lower/digit/special.
- **JWT.** HS256, `jti`-based revocation, `token_valid_after` invalidation on password change/reset,
  configurable expiry (`JWT_EXPIRATION_MS`, default 24 h).
- **CORS.** Explicit origin allow-list from `app.cors.allowed-origins` (default
  `http://localhost:5173`) — **never `*`**, credentials allowed, methods restricted.
- **DTO-only responses.** Controllers return records; `UserResponse` exposes no `password_hash`.
- **Photo access.** Private bucket; the browser only ever receives a short-lived signed URL
  (TTL default 600 s). The **service-role key stays server-side** and is never bundled into React.
- **Secrets.** All credentials via environment variables; only `.env.example` templates are committed
  (see §9). `.env` files are git-ignored in both `backend/` and `frontend/`.

---

## 6. Frontend — UI/UX, Navigation & Responsiveness

- **One shell for all pages.** `shared/WorkspaceShell.jsx` renders the green gradient sidebar, brand
  block, user card and sign-out; it collapses to an off-canvas drawer with a scrim below **900px** and
  closes on navigation.
- **Branding preserved.** Brand remains **CogOnline** (logo mark + wordmark) per the confirmed
  decision; the green theme (`--accent #10b981`) from the mockups is applied consistently.
- **Navigation (role-aware).**
  - *Admin:* Dashboard, Document Requests, **Resident Management**, Certificate Fees, My Profile,
    Change Password, Logout.
  - *Resident:* Dashboard, Request a Document, My Requests, My Profile, Change Password, Logout.
  - Routes are guarded in `App.jsx` (anonymous → `/login`, wrong role → their home); unknown paths
    render the new **404 Not Found** page.
- **Screens implemented.** Resident Dashboard (photo hero + quick actions), Edit Profile (photo
  upload/preview/remove with progress), Request form + My Requests, Request Detail (payment submit
  for residents; payment confirmation + status actions for staff), Admin Dashboard (live stat tiles),
  **Resident Management** (search/filter/pagination/drawer/inline edit/activate), Certificate Fees,
  Change Password, 404.
- **States & UX.** Loading spinners, success/error banners, field-level messages, empty states,
  confirmation dialogs (`window.confirm` for activate/deactivate), and automatic redirect on session
  expiry via `handleExpiredSession`.
- **Responsiveness.** Layouts are verified at 320/375/425/768/1024/1440 px: sidebar drawer, stacked
  cards, 2-column→1-column form grids, horizontally scrollable tables, full-width mobile buttons,
  large touch targets, and no horizontal overflow. Admin stat grid folds to 2 columns at 480px.

---

## 7. External Integrations

Two genuine external systems are integrated from the Spring Boot backend (Supabase PostgreSQL and a
static payment catalog are **not** counted):

1. **Notification gateway (webhook)** — `NotificationService` posts the password-reset code to
   `app.notify.webhook-url` (e.g. an email/SMS/Lark relay). Failures are logged and swallowed so a
   down gateway never breaks password recovery; when unconfigured the code is only logged server-side.
2. **PSGC public address API** — `AddressLookupService` queries `https://psgc.gitlab.io/api`
   (regions/provinces/cities/barangays) via `AddressController`.

Plus **Supabase Storage** over its HTTP API (`StorageService`) for photo upload/sign/delete.

All external calls share one `RestTemplate` with **strict timeouts**
(`app.external.connect-timeout-ms` = 4000, `app.external.read-timeout-ms` = 8000), so a slow or
unavailable third party cannot hang a request thread. Errors are logged; API keys/URLs come from
environment variables and are never sent to React.

---

## 8. Automated Testing & Verification

### Backend — `./mvnw test` → **BUILD SUCCESS** (28 tests, 0 failures, 0 errors)

| Test class | Tests | Covers |
|-----------|:----:|--------|
| `ApiIntegrationTest` (MockMvc + real Security filter chain) | 18 | 401 for missing/malformed tokens; 403 when a resident hits admin APIs; admin stats; logout revocation; profile update success + 400 validation; IDOR on request detail; workflow approval + history; 409 invalid transition; 400 rejection-without-remarks; 409 duplicate request; photo upload type/size/valid-PNG; change-password wrong + correct; forgot-password never returns the token |
| `PasswordPolicyTest` | 8 | Password strength, phone normalization/validation, DOB range, civil status |
| `AddressLookupServiceTest` | 2 | PSGC success + graceful degradation when the API is unavailable |

Repositories, the storage client and the notification gateway are mocked (`@MockBean`), so the suite
runs with **no database and no network**.

### Frontend — `npm run build` → **success** (128 modules, `dist/` emitted)

`npm run lint` reports 2 non-blocking `react-hooks/exhaustive-deps` warnings and 1 pre-existing
`no-undef` (`__dirname`) in the untouched `vite.config.js`. No errors originate from the new code.

---

## 9. Configuration, Deployment & Remaining Issues

### Environment variables

**Backend** (`backend/.env.example`) — set in the shell/IDE, never committed:

| Variable | Purpose |
|----------|---------|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Supabase PostgreSQL (session pooler) |
| `JWT_SECRET`, `JWT_EXPIRATION_MS` | JWT signing secret (≥32 chars) and lifetime |
| `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `SUPABASE_PHOTO_BUCKET`, `SUPABASE_SIGNED_URL_TTL` | Storage (bucket defaults to `resident-photos`) |
| `FRONTEND_URL` | CORS origin allow-list (never `*`) |
| `PSGC_BASE_URL`, `EXTERNAL_CONNECT_TIMEOUT_MS`, `EXTERNAL_READ_TIMEOUT_MS`, `NOTIFY_WEBHOOK_URL` | External integrations |

**Frontend** (`frontend/.env.example`) — `VITE_API_URL` only (no secrets client-side).

### Supabase Storage setup

1. In Supabase → **Storage**, create a **private** bucket named **`resident-photos`**.
2. The schema (and the `photo_path`, `photo_mime`, `photo_updated_at`, `token_valid_after`
   columns) is created/migrated automatically when the backend starts. If you prefer the manual
   path, run `backend/sql/schema.sql` (or `backend/sql/migration-increment3.sql`) in the SQL Editor.
3. Put the project URL, **service-role key** (server-side only), bucket and TTL into the backend env.
4. Nothing extra is needed in React: uploads post multipart to `POST /api/profile/photo`, and the UI
   loads photos through short-lived signed URLs from `GET /api/photos/{userId}`.

### Run commands

```powershell
# Backend (Windows PowerShell)
cd backend
$env:DB_URL="jdbc:postgresql://<ref>.pooler.supabase.com:5432/postgres?sslmode=require"
$env:DB_USER="postgres.<ref>"; $env:DB_PASSWORD="<password>"; $env:JWT_SECRET="<32+ chars>"
$env:SUPABASE_URL="https://<ref>.supabase.co"; $env:SUPABASE_SERVICE_ROLE_KEY="<service-role>"
$env:FRONTEND_URL="http://localhost:5173"
.\mvnw.cmd spring-boot:run          # run API on :8080
.\mvnw.cmd test                     # 28 tests

# Frontend
cd frontend
npm install
npm run dev                         # Vite dev server on :5173
npm run build                       # production build
```

### Remaining issues / follow-ups (honest list)

- Bucket `resident-photos` and all env values must still be created in the deployed Supabase project
  before photo uploads work end-to-end (the code returns `STORAGE_NOT_CONFIGURED` if unset).
- When `NOTIFY_WEBHOOK_URL` is unset, reset codes are only logged server-side — a real gateway must be
  configured for production delivery.
- `ResetPassword` requires the resident to arrive with a code (delivered out-of-band); there is no
  in-app display by design (ISS-03).
- Frontend lint is not fully clean due to pre-existing config warnings (see §8); these are non-blocking
  and outside the scope of this increment.
