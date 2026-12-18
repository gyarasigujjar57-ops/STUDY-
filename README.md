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
- Admin course changes are persisted through the Worker API to D1 when deployed; draft/archived courses are hidden from the student catalogue.
- API/authentication design is documented in `docs/BACKEND_AUTH_API_CONTRACT.md`.
- Premium visual and motion tokens are documented in `docs/PREMIUM_UI_MOTION_BLUEPRINT.md`.
- Backend source under `backend/` includes Worker auth, admin course CRUD, audit records and `GET /v1/courses` (published courses only). D1 migrations `0001` and `0002` define the schema and single-owner guard. This source is not deployed or connected to a live D1 database yet.
- Cloudflare resource provisioning, migration execution, Worker deployment, exact CORS origin configuration, live credentials and end-to-end tests remain pending. Student login, batch/content/test APIs and full role-management UI remain pending.
- Build verification has not been run; no release APK is available yet.
