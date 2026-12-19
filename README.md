# DRS Study World

An offline-first, admin-managed study platform for Android.

## Product decisions
- Recorded classes only. No live classes.
- Video playback is streaming-only; the app does not provide permanent video downloads.
- Admin-managed courses, batches, subjects, syllabus, videos, notes, books, tests, timetable, reminders, homework, attendance, jobs and notifications.
- Student-facing use is intended to remain free.
- Prefer open-source dependencies and free-tier infrastructure; no paid API is mandatory.
- Offline access for locally stored timetable, reminders, progress and previously synced text/test data.
- Network-dependent features (streaming, new content, recruitment updates and sync) require internet.

## Planned architecture
- Android: Kotlin, Jetpack Compose, AndroidX Media3, Room, WorkManager.
- Admin: static web dashboard in `admin/index.html`; signs in through the Worker API and manages courses.
- Backend: Cloudflare Worker API + D1 for the current implementation; keep the API boundary replaceable.
- Video: external streaming/CDN URL configured by admin; enforce authorized playback where supported.
- Zero-cost content mode: Admin stores HTTPS video/PDF/notes links only; media bytes are hosted by the external provider, not D1/R2. No media-upload route or automatic paid storage is enabled. External providers may impose their own quotas, access rules and availability limits.

## Development phases
1. Android shell and navigation.
2. Admin/content API contract and authentication.
3. Batch/course/syllabus content management.
4. Streaming video player and playback progress.
5. Notes and books viewer.
6. Timetable, reminders and offline persistence.
7. Test engine, results and revision.
8. Recruitment information and official-source links.
9. Security, accessibility, device testing and release build.

## Important limitations
“Free forever” cannot be guaranteed for third-party hosting, bandwidth, domains or platform services. The project will avoid mandatory paid services and be designed for portability, but free-tier quotas and provider terms can change.

## Current status
- Premium Compose dashboard, module navigation, animated screen transitions and ambient hero glow are committed.
- Admin Panel now has API-based sign-in and course create/edit/publish/archive workflows. The access token stays in page memory; the API URL is saved in browser local storage.
- Android Courses tab now calls the public published-course endpoint and displays the same course records; the Worker HTTPS URL is entered once in the app and stored in app preferences.
- Admin course changes are persisted through the Worker API to D1; draft/archived courses are hidden from the student catalogue.
- Cloudflare D1 `drs-study-world` was created and migrations `0001` + `0002` were applied. The existing BHARAT AI database was not reused.
- Worker `drs-study-world-api` is deployed with the D1 binding and exact Admin CORS origin. Admin Panel is deployed on Cloudflare Pages at `https://drs-study-world-admin.pages.dev`.
- First Owner setup is present in the Admin UI, but the Worker secret `BOOTSTRAP_SECRET` still needs to be added manually in Cloudflare before the Owner account can be created. Runtime HTTP and end-to-end tests have not yet been completed.
- API/authentication design is documented in `docs/BACKEND_AUTH_API_CONTRACT.md`.
- Premium visual and motion tokens are documented in `docs/PREMIUM_UI_MOTION_BLUEPRINT.md`.
- Backend source under `backend/` includes the deployed JavaScript entrypoint `backend/src/worker.js`, its TypeScript source, Wrangler config, auth, admin course CRUD, audit records and published-only student catalogue endpoint.
- Pending: set `BOOTSTRAP_SECRET`, create the first Owner account, perform real HTTP/CORS/login/course-sync tests, and build/test the Android APK. Student login, batch/content/test APIs and full role-management UI remain pending.
- Build verification has not been run; no release APK is available yet.
