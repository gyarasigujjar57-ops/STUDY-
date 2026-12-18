# DRS Study World — Premium UI & Motion Blueprint

## Visual direction
- Brand: DRS Study World
- Theme: Midnight Black / deep navy with Electric Blue and restrained Gold accents.
- Surfaces: layered dark panels, thin translucent borders, rounded 18–28dp corners.
- Typography: high-contrast headings, compact metadata, readable body text.
- Layout: responsive two-column module grid on phones; scrollable content; bottom navigation.

## Motion principles
Motion should communicate hierarchy and state, not delay study tasks.
- Screen changes: short fade + small horizontal movement (about 200–260ms).
- Hero ambience: slow, low-amplitude glow pulse; no flashing.
- Cards: restrained elevation and accent treatment; tap feedback should remain immediate.
- Progress: animate only when real progress data is available.
- Loading: use lightweight skeleton/shimmer only for actual network loading.
- Respect Android animation scale / reduced-motion preferences in a later accessibility pass.
- Avoid continuous heavy 3D rendering, particle fields and large blur layers on low-memory devices.

## Design tokens
| Token | Value |
|---|---|
| Night background | #07111F |
| Deep background | #0B1B30 |
| Panel | #101F33 |
| Raised panel | #172A43 |
| Electric Blue | #36B7FF |
| Gold | #E8C36A |
| Primary text | #F4F7FC |
| Secondary text | #9BAFC7 |
| Standard card radius | 20–22dp |
| Hero radius | 28dp |

## Current Android UI implementation
- Compose-based premium dark dashboard.
- Animated screen transitions.
- Subtle ambient hero glow.
- Module cards for the planned learning sections.
- Bottom navigation for Home, Courses, Saved and Profile.
- Module cards open a detail screen and provide honest content-integration status.

## Not implemented yet
- Real login, backend, admin panel or remote content.
- Real course/video/test data and playback.
- Persisted bookmarks, profile or progress.
- Accessibility/reduced-motion setting and device performance profiling.
- Build verification and APK release.

## Performance guardrails
- Prefer Compose animations and standard drawing over continuous 3D scenes.
- Keep motion short and low amplitude.
- Do not autoplay video or download permanent video files.
- Load images only when needed and cache with limits.
- Test on the target Android phone before enabling richer effects.
