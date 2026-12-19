# DRS Study World — Product Specification

## Non-negotiable product rules
1. No live classes. Recorded classes only.
2. Streaming-only videos; no permanent in-app video downloads.
3. Student-facing platform is intended to be free.
4. No mandatory paid API, subscription, or billing dependency.
5. Offline-first for reminders, timetable, locally cached metadata, synced tests and progress.
6. Admin can create, edit, publish, unpublish, archive and delete learning content without requiring an APK update.

## Student modules
- Home dashboard and announcements
- Courses and batches
- Subjects, syllabus, chapters and topics
- Recorded video classes with landscape/fullscreen, seek, speed, quality selection and resume position
- Notes and digital books/PDF viewer
- Daily, chapter, subject, weekly and full mock tests
- Results, explanations and incorrect-question review
- Spaced revision and flashcards
- Timetable and reminders (study, water, meals, breaks)
- Attendance history and class participation
- Doubt submission and responses
- Government recruitment notices with official-source URLs
- Search, bookmarks, profile and progress

## Admin modules
- Dashboard and role/permission management
- Student and batch management
- Course, subject, syllabus, chapter and topic editor
- Video metadata and streaming URL manager
- Notes, book and resource manager
- Test builder (questions, options, correct answer, marks, negative marks, duration, schedule)
- Revision set manager
- Timetable and reminder manager
- Attendance session and register manager
- Recruitment notice manager
- Notifications and announcements
- Feature visibility/order controls
- Audit log, backup/export and content restore

## Content publishing model
Draft -> Review -> Published -> Archived.
Only authorized admins can publish. Every content record should include created/updated timestamps and author identity. Destructive changes should be recoverable where feasible.

## Offline behavior
Available offline: app shell, synced timetable, reminder schedules, progress snapshot, downloaded text metadata and tests explicitly marked for offline use.
Requires internet: video streaming, new content, remote authentication, recruitment verification and server sync.
Video files are not stored permanently by this app. Temporary player/network buffers may still use device cache.

## Technical direction
- Android: Kotlin, Jetpack Compose, AndroidX Media3.
- Local persistence: Room/SQLite (planned).
- Background sync: WorkManager (planned).
- Backend: documented REST API behind a replaceable service interface (planned).
- Admin panel: responsive web app (planned).
- Video delivery: admin-configured HTTPS streaming source; hosting must permit the intended traffic and playback.

## Privacy and security
- Least-privilege admin roles.
- Secure password hashing on the server; never store plaintext passwords.
- HTTPS for remote requests.
- Validate and sanitize admin content.
- Avoid collecting sensitive identity data unless essential.
- Provide account/data export and deletion policy before public launch.

## Free-tier reality
The codebase will not require paid APIs. Third-party hosting, bandwidth, domain registration, app distribution and provider quotas may change or become paid. No honest design can promise unlimited service forever at zero cost. Keep providers replaceable and test a no-cost deployment path before launch.

## Current implementation status
The initial Android Compose dashboard scaffold exists. Navigation actions, backend, database, admin panel, streaming playback, alarms, tests and release packaging remain to be implemented and tested.
