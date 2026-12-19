# DRS Study World — Deployment Status

Last checked: 2026-12-19

## Provisioned and confirmed
- Cloudflare D1 database: `drs-study-world`, separate from BHARAT AI.
- Applied migrations: `0001_initial.sql`, `0002_single_owner.sql`.
- Tables: `users`, `sessions`, `login_attempts`, `courses`, `audit_events`.
- Worker: `drs-study-world-api`; URL: https://drs-study-world-api.gyarasigujjar57.workers.dev
- Worker D1 binding: `DB` -> `drs-study-world`.
- Worker origin: `https://drs-study-world-admin.pages.dev`.
- Worker secrets are present by binding name: `BOOTSTRAP_SECRET`, `PASSWORD_PEPPER`. Secret values are not read or displayed.
- Worker deployment ID: `b44c53b9f4884abaaa32e0b2eccf14f3` (latest verified upload after password pepper separator normalization).
- Worker source commit: `45681fd5ba5ede1186ee2e6ed8e764293e63229b`.
- Observability and persistent invocation logs are enabled (re-applied after script upload).
- Cloudflare Pages project: `drs-study-world-admin`; URL: https://drs-study-world-admin.pages.dev
- Admin panel source includes first-owner bootstrap, login and course draft/publish/archive controls.
- Android published-course screen is preconfigured with the Worker URL.

## Security implementation
- PBKDF2-HMAC-SHA-256 uses 100,000 iterations because the deployed Workers Web Crypto runtime reported that higher counts are unsupported.
- A required server-side `PASSWORD_PEPPER` is combined with the password before hashing. Do not rotate or replace it after users are created unless a password-hash migration is performed.
- Access and refresh tokens are random opaque values; only token digests are stored.
- Refresh rotation uses a conditional update to reject replayed refresh tokens.
- Login throttling is stored in D1 by IP+email key. This is baseline protection, not a substitute for Cloudflare edge rate limiting/WAF.
- Owner bootstrap still requires a successful real HTTP test. Do not claim the Owner account exists until D1 confirms it.

## Not yet verified / incomplete
- Direct public HTTP health, CORS, bootstrap, login, refresh, logout and course CRUD tests have not succeeded in this session. The web retrieval tool could not access the Worker URL; this is not proof the Worker is down.
- D1 currently reports zero Owner/Admin accounts.
- The Admin Panel browser workflow has not been end-to-end tested.
- A GitHub Actions debug-APK workflow has been added at `.github/workflows/android-apk.yml` (Gradle 8.9, JDK 17). No workflow run result has been returned yet; APK generation, installation and device tests remain unverified.
- Android student login is still placeholder UI; the repository has only an auth interface/DTOs, not a wired implementation.
- Real student registration, content/batch/subject/video/notes/test APIs, student progress, timetable sync, notifications and role-management remain to be implemented.
- No release APK is available yet.

## Next release gates
1. Verify public Worker health and CORS with real HTTP requests.
2. Validate bootstrap secret without exposing its value; create the first Owner; then remove the bootstrap secret.
3. Test login, refresh replay rejection, logout and Admin course CRUD.
4. Expand the content schema and APIs for batches, subjects, syllabus, recorded video links, notes and tests.
5. Connect Android login and course/content screens to the API.
6. Run Gradle build and device tests; only then generate and label an APK.

## Cost and scope
- No paid AI API has been added.
- Free-tier quotas and provider terms can change; unlimited/free-forever hosting is not guaranteed.
- Existing BHARAT AI resources were not reused.
