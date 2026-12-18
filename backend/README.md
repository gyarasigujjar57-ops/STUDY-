# DRS Study World API (Cloudflare Worker + D1)

This folder contains the first deployable backend slice. It is source code only; no Cloudflare Worker or D1 database has been provisioned or deployed by this commit.

## Included
- Admin bootstrap protected by a server-side `BOOTSTRAP_SECRET`; it closes after the first admin/owner exists.
- Email/password login with PBKDF2-HMAC-SHA-256 password hashing (600,000 iterations), opaque random access/refresh tokens, hashed token storage and refresh rotation.
- Login attempt throttling stored in D1.
- Authenticated `/v1/me`.
- Admin-only course list/create/update/archive endpoint. New courses start as drafts.
- Public `GET /v1/courses` returns only published course metadata for the Android catalogue.
- `0002_single_owner.sql` adds a database-level unique owner guard for concurrent bootstrap attempts.
- Audit events for course create/update.
- CORS allows the configured `ADMIN_ORIGIN` only.

## D1 setup
1. Create a Cloudflare D1 database in your Cloudflare account.
2. Apply `migrations/0001_initial.sql` to that database.
3. Bind the database as `DB` on the Worker.
4. Add `BOOTSTRAP_SECRET` as a Worker secret. Never commit it or put it in the Android app.
5. Set `ADMIN_ORIGIN` to the exact HTTPS origin serving the admin panel.
6. Deploy the Worker and verify `GET /health`.

Use your current Cloudflare dashboard/CLI instructions to provision the resources. This repository intentionally does not contain account IDs, database IDs, API tokens or secrets.

## First owner setup
Send one request from a trusted setup client to `POST /v1/admin/bootstrap` with:
- Header: `X-Bootstrap-Secret: <secret>`
- JSON: `{ "email": "...", "displayName": "...", "password": "at-least-12-characters" }`

The endpoint creates the first owner only. It returns access and refresh tokens; keep them private. Do not call it from a public page or expose the bootstrap secret to browsers. After the first owner exists, the endpoint returns `BOOTSTRAP_CLOSED`.

## API
- `POST /v1/auth/login` — JSON email/password.
- `POST /v1/auth/refresh` — JSON refreshToken; rotates both tokens.
- `POST /v1/auth/logout` — JSON refreshToken; revokes session.
- `GET /v1/me` — Bearer access token.
- `GET /v1/courses` — public published-course catalogue; draft and archived rows are excluded.
- `GET /v1/admin/courses` — admin/owner only.
- `POST /v1/admin/courses` — admin/owner only; creates draft.
- `PATCH /v1/admin/courses/:id` — admin/owner only; update title/description/status.

## Important security/deployment gates
- Configure HTTPS and an exact admin origin before public use.
- Keep bootstrap secret server-side; use it once, then rotate/remove it from Worker secrets.
- Login throttling here is a baseline per IP+email key; add Cloudflare rate limiting/WAF before public production use.
- Add verified email/password recovery, student registration/invitations, role-management UI, batch scoping, content/test endpoints and automated security tests before opening to students.
- `admin/index.html` and the Android Courses tab are wired to these API routes in source. They will only work after the Worker and D1 are deployed, the Admin origin is allowed, and the Worker URL is configured in both clients.
- Cloudflare free-tier limits and availability can change; no unlimited/free-forever hosting promise is made.


## Client connection steps
1. Host `admin/index.html` on HTTPS (for example, a static site host).
2. Set Worker variable `ADMIN_ORIGIN` to the exact origin only (scheme + host; no path), for example `https://your-admin-host.example`.
3. Sign in on the Admin page using the first owner credentials. Create a course as Draft, then edit it to Published.
4. In Android > Courses, enter the deployed Worker HTTPS URL once. The app stores it locally and requests `GET /v1/courses`.
5. Confirm the published course appears. Draft and Archived courses must not appear.

The Admin page stores the API base URL in browser local storage, but does not persist access tokens across reloads. The Android app stores only the API base URL in app preferences. The public student endpoint exposes published course title/description only; do not put private student data in course descriptions.
