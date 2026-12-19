# DRS Study World — Pro All-in-One Roadmap & Gap Audit

Audit basis: repository source inspected on 2026-12-19. A source-code feature is marked "implemented in source" only when a corresponding route or screen was found. This is not a claim that the deployed service or APK has passed runtime testing.

## Product target

A polished, all-in-one learning platform for Android with a separate admin workspace. Keep the current zero-mandatory-spend decision: use external HTTPS media/document links, open-source dependencies and free tiers where practical. Do not promise unlimited hosting, bandwidth, notifications or third-party quotas.

## Existing code found

| Area | Source status | Runtime status |
|---|---|---|
| Worker API and D1-backed backend | Present | Deployment and integration need verification |
| Login/session and registration protections | Present in Worker source | End-to-end auth test pending |
| Course catalogue and admin course publishing | Present | Admin-to-app sync test pending |
| Curriculum hierarchy (course/subject/chapter/lesson/resource) | Present in Worker/Admin source | Full content workflow test pending |
| Question bank and test authoring | Present | Bulk import and validation test pending |
| MCQ test attempts, server grading, timer/auto-submit fields | Present | Full exam scenario test pending |
| Test history/results and admin analytics | Present | Score/report reconciliation test pending |
| Homework and submissions | Present | End-to-end test pending |
| Student directory/invitations and course access | Present | Security/role tests pending |
| Timetable and announcements | Present | Delivery and sync tests pending |
| Android Test Center and Test History screens | Present | Build/device test pending |
| Android course/test API connection | Present in source | Live backend test pending |

## Remaining product work

### P0 — Release blockers
- [ ] Reconcile README/status documentation with current Worker, Admin and Android source.
- [ ] Configure bootstrap secret securely and create the first Owner account.
- [ ] Verify production Worker, D1 binding, CORS, authentication and Admin origin.
- [ ] Run real login, registration, session expiry, rate-limit and authorization tests.
- [ ] Verify Admin-created course/content/test appears correctly in the student app.
- [ ] Verify server-side grading, negative marking, pass marks, attempt limits, shuffled questions, timer expiry and duplicate submission handling.
- [ ] Build debug APK, install on a real Android device, inspect crashes and network failures.
- [ ] Configure release signing safely; never commit signing keys or secrets.
- [ ] Verify privacy: tokens, student data, logs and local storage; document data deletion/retention.

### P1 — Complete the premium learning experience
- [ ] Premium Home dashboard: continue learning, recent content, upcoming tests, announcements and progress.
- [ ] Admin-managed home banners/hero carousel with image, destination, schedule, publish/archive and ordering.
- [ ] Complete Books/Library experience: categories, search, filters, PDF/external link open, bookmarks and recently opened.
- [ ] Complete video lesson experience: external streaming links, playback error states and progress/resume where supported.
- [ ] Student progress view: course/subject/chapter completion and test performance.
- [ ] Search across courses, lessons, notes, books and tests.
- [ ] Empty, loading, offline, retry and broken-link states across every module.
- [ ] Accessibility: scalable text, contrast, touch targets and screen-reader labels.

### P2 — Academic and communication tools
- [ ] Bulk question import (CSV/JSON template), validation, duplicate detection and preview before publish.
- [ ] Question bank filters by course, subject, chapter, topic and difficulty.
- [ ] Test configuration UI: duration, marks, negative marking, pass marks, attempts, availability window and shuffle.
- [ ] Detailed answer review with explanation and per-question marks.
- [ ] Revision sets, wrong-answer practice and saved questions.
- [ ] Attendance module and reports.
- [ ] Homework due dates, attachments/links, review status and feedback.
- [ ] Reminder scheduling and in-app notification inbox.
- [ ] Push notifications only after choosing and verifying a provider; no promise of unlimited free delivery.

### P3 — Administration and operations
- [ ] Granular roles: Owner, Admin, Teacher/Content Editor, with server-side permission checks.
- [ ] Admin-managed banners, books, resources, batches and content ordering.
- [ ] Audit log viewer and safe destructive-action confirmation.
- [ ] Student account activation/deactivation and course enrolment verification.
- [ ] Reports export (CSV) and date/course filters.
- [ ] Backup/export and documented D1 migration/restore procedure.
- [ ] App settings, support/about, privacy policy and terms pages.

### P4 — Optional all-in-one extensions
- [ ] Recruitment/job updates with official-source links and last-checked timestamps.
- [ ] Syllabus, exam pattern and eligibility reference pages with source/date labels.
- [ ] Calendar view for exams, homework and timetable.
- [ ] Multi-language UI and content labels.
- [ ] Offline cache for previously synced text, timetable and selected test data; clearly label what requires internet.
- [ ] Optional in-app payments only if the product owner later approves a provider and its fees/compliance. Do not add payment processing by assumption.

## Acceptance criteria

1. Every admin-managed item has Draft, Published and Archived states where appropriate.
2. Only authorized users can create, edit, publish or delete content; permissions are enforced by the backend, not only hidden UI buttons.
3. Students see only published content and content allowed by their enrolment/access.
4. Tests are graded on the server; results and history agree with the saved attempt.
5. External media failures show a useful retry/fallback message and do not crash the app.
6. All primary screens have loading, empty, error and offline states.
7. Android debug build installs and passes smoke tests before release signing.
8. No paid service, unlimited quota or release readiness is claimed without verification.

## Next implementation order

1. Finish the P0 source/runtime audit and fix any integration blockers.
2. Implement Admin banner management end-to-end (D1/API/Admin/Android home).
3. Implement granular Owner/Admin/Teacher/Editor roles with backend enforcement.
4. Complete Books/Library and student progress/search.
5. Add bulk question import and full test configuration/review.
6. Complete device QA and signed release build.

## Current change

This roadmap is committed on branch `feature/pro-roadmap-and-gap-audit`. It does not alter the production app, backend or database.
