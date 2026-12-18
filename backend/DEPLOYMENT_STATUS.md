# DRS Study World — Deployment Status

Last checked: 2026-12-19

## Provisioned
- Cloudflare D1 database: `drs-study-world` (separate from BHARAT AI).
- Applied migrations: `0001_initial.sql`, `0002_single_owner.sql`.
- Confirmed tables: `users`, `sessions`, `login_attempts`, `courses`, `audit_events`.
- Cloudflare Worker: `drs-study-world-api`.
- Worker D1 binding: `DB` -> `drs-study-world`.
- Worker CORS allow-origin: `https://drs-study-world-admin.pages.dev`.
- Worker URL: `https://drs-study-world-api.gyarasigujjar57.workers.dev`.
- Cloudflare Pages project: `drs-study-world-admin`.
- Admin URL: `https://drs-study-world-admin.pages.dev`.
- Admin panel has first-owner bootstrap, login, course list/create/edit/publish/archive.
- Android Courses screen is preconfigured with the Worker URL.

## Required before first login
1. In Cloudflare Dashboard, open Workers & Pages -> `drs-study-world-api` -> Settings -> Variables and Secrets.
2. Add a Secret named exactly `BOOTSTRAP_SECRET`. Create a long random value yourself; do not use your account password and do not put this value in GitHub or the Android app.
3. Open the Admin URL and select First-time Owner Setup. Enter that one-time code, your display name, email and a password you choose. Do not share the password in chat.
4. After the Owner account is created, the bootstrap route closes because an admin/owner already exists. Remove the `BOOTSTRAP_SECRET` Worker secret from Cloudflare after setup.

## Verification limits
- Cloudflare API confirms the Worker deployment, its D1 binding, Pages deployment success and D1 schema.
- Direct HTTP tests against the public Worker/Pages URL were not completed in this session.
- Android Gradle build, APK generation and device tests have not been run.
- Do not treat this as production-ready until runtime, CORS, bootstrap, login, course publishing and Android sync tests pass.

## Cost and scope
- No paid AI API was added.
- Cloudflare free-tier limits and terms can change; this is not an unlimited/free-forever guarantee.
- Existing BHARAT AI resources were not reused.
