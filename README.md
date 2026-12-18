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
- Admin: web dashboard (planned).
- Backend: replaceable API layer; avoid hard dependency on one hosting vendor.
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
Repository initialized. The starter implementation is under development; no release APK is available yet.
