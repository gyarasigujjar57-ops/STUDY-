# DRS Study World API (Cloudflare Worker + D1)

The first backend slice is deployed. `src/worker.js` is the JavaScript entrypoint currently deployed; `src/index.ts` is the typed source version. `wrangler.toml` records the Worker and D1 binding. Cloudflare D1 and the Worker have been provisioned; see `DEPLOYMENT_STATUS.md`.

## Included
- Admin bootstrap protected by a server-side `BOOTSTRAP_SECRET`; it closes after the first admin/owner exists.
- Email/password login with PBKDF2-HMAC-SHA-256 password hashing (100,000 iterations, the observed Workers Web Crypto runtime ceiling) with a required server-side `PASSWORD_PEPPER`, opaque random access/refresh tokens, hashed token storage and conditional refresh-token rotation.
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
4. Add `BOOTSTRAP_SECRET` and `PASSWORD_PEPPER` as Worker secrets. Never commit them or put them in the Android app. The deployed Worker currently has both secret bindings; do not replace `PASSWORD_PEPPER` after creating accounts, or existing password hashes will no longer verify.
5. Set `ADMIN_ORIGIN` to the exact HTTPS origin serving the admin panel.
6. Deploy the Worker and verify `GET /health`.

Use your current Cloudflare dashboard/CLI instructions to provision the resources. This repository intentionally does not contain account IDs, database IDs, API tokens or secrets.

## First owner setup
The deployed Admin Panel includes a First-time Owner Setup form. After adding `BOOTSTRAP_SECRET` in Cloudflare, open the Admin URL, choose First-time Owner Setup, and enter the one-time setup code, your display name, email and a password you create locally. Do not share the password in chat. The panel calls `POST /v1/admin/bootstrap` with:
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
- `admin/index.html` and the Android Courses tab are wired to the deployed API. The Admin API URL and Android API URL are preconfigured in source. The Owner setup is not yet verified; the existing `BOOTSTRAP_SECRET` value has not been validated by a successful HTTP bootstrap test.
- Cloudflare free-tier limits and availability can change; no unlimited/free-forever hosting promise is made.


## Client connection steps
1. Open `https://drs-study-world-admin.pages.dev`.
2. Confirm the existing Worker secrets `BOOTSTRAP_SECRET` and `PASSWORD_PEPPER` are present. Do not change `PASSWORD_PEPPER` after any account is created.
3. Use the Admin page First-time Owner Setup form to create the Owner account. Choose a strong password yourself; do not send it to anyone.
4. Sign in, create a course as Draft, then edit it to Published.
5. Android > Courses is preconfigured to call `GET /v1/courses`; after the app is built and installed, confirm the published course appears. Draft and Archived courses must not appear.

The Admin page stores the API base URL in browser local storage, but does not persist access tokens across reloads. The Android app stores only the API base URL in app preferences. The public student endpoint exposes published course title/description only; do not put private student data in course descriptions.
