# DRS Study World — Backend & Authentication Contract

Status: first backend slice deployed. Cloudflare Worker `drs-study-world-api`, D1 database `drs-study-world`, and Cloudflare Pages Admin site are provisioned. The first Owner account is not created yet because `BOOTSTRAP_SECRET` still needs to be added. Runtime/end-to-end verification is pending.

## Architecture
- Android Compose UI -> repository interfaces -> HTTPS API client.
- Admin web client -> same HTTPS API with role-based permissions.
- Backend and database remain replaceable deployment choices.
- Video assets are admin-configured HTTPS streaming metadata; no permanent in-app video downloads.
- Never put API keys, service credentials or admin passwords in the Android APK or public repository.

## Authentication rules
- Email/password sign-in over HTTPS only.
- Password hashing and verification happen server-side. The current Worker source uses PBKDF2-HMAC-SHA-256 with 600,000 iterations; review this choice and benchmark it on the deployment runtime before production.
- Never store plaintext passwords or log credentials.
- Use short-lived access tokens and rotating refresh tokens; revoke refresh sessions on sign-out.
- Store client tokens using Android Keystore-backed encrypted storage when persistence is implemented.
- Rate-limit login and recovery endpoints; use generic error messages to reduce account enumeration.
- Enforce admin roles and permissions server-side on every request.
- Public student registration must never grant admin roles.
- Password reset must use a verified email flow.

## Initial REST endpoints
| Method | Path | Purpose |
|---|---|---|
| POST | /v1/auth/login | Verify credentials and create session |
| POST | /v1/auth/refresh | Rotate refresh token |
| POST | /v1/auth/logout | Revoke refresh session |
| POST | /v1/auth/password/forgot | Start verified reset flow |
| POST | /v1/auth/password/reset | Complete reset using one-time token |
| GET | /v1/me | Current user and roles |
| GET | /v1/courses | Public catalogue containing published courses only |
| GET | /v1/admin/dashboard | Admin summary |
| GET/POST | /v1/admin/courses | List/create courses |
| PATCH/DELETE | /v1/admin/courses/{id} | Update/archive course |
| GET/POST | /v1/admin/content | List/create content metadata |
| PATCH | /v1/admin/content/{id} | Update/publish/archive content |
| GET/POST | /v1/admin/tests | List/create tests |
| PATCH | /v1/admin/tests/{id} | Update/publish tests |

## Login request
```json
{
  "email": "student@example.com",
  "password": "provided-by-user"
}
```

## Login success response
```json
{
  "accessToken": "short-lived-token",
  "refreshToken": "rotating-refresh-token",
  "expiresAt": 1893456000,
  "user": {
    "id": "user-id",
    "displayName": "Student",
    "email": "student@example.com",
    "roles": ["student"]
  }
}
```

## Authorization model
- student: read published content assigned or public; manage own profile, tests and progress.
- teacher/editor: manage assigned learning content; cannot grant roles or publish outside assigned scope.
- admin: manage users, courses, syllabus, resources, tests, announcements and publishing.
- owner: manage admin accounts, role grants, system configuration and audit exports.
- Every write records actor ID, timestamp, action and target resource in an audit log.

## Content lifecycle
draft -> review -> published -> archived.
Student endpoints return published content only and enforce batch/course access on the server.

## Suggested core resources
User, Role, Permission, Course, Batch, Enrollment, Subject, Chapter, Topic, VideoAsset, Note, Book, Test, Question, TestAttempt, TimetableEntry, Reminder, Homework, Attendance, Announcement, AuditEvent.

## Implementation status
- Implemented in source: first-owner bootstrap, PBKDF2 password hashing, hashed opaque tokens, refresh rotation, logout, login throttling, `/v1/me`, admin-only course list/create/update and audit events.
- Client wiring exists and the Admin Panel is deployed: Admin HTML uses login/refresh/logout and course CRUD routes; Android Courses tab reads the published-only `/v1/courses` endpoint. Worker and D1 are deployed/provisioned; first-owner bootstrap and runtime testing are pending.
- Not implemented: student sign-up/invitations, verified password recovery, complete content/test/batch endpoints, role-management UI, deployment and end-to-end security tests. Student account sign-in is not yet wired into Android.

## Deployment gate before real login
1. Provision backend/database without embedding credentials in the app.
2. Configure HTTPS domain and server-side secrets.
3. Implement password hashing, token rotation, rate limits and role checks.
4. Run API and security tests.
5. Configure Android API base URL.
6. Wire AuthRepository to the real API and only then enable successful sign-in states.

No live sign-in is possible until `BOOTSTRAP_SECRET` is set and the first Owner is created. End-to-end sign-in and catalogue sync must still be tested on the live clients.
