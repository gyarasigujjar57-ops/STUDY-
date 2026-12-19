PRAGMA foreign_keys = ON;
CREATE TABLE IF NOT EXISTS announcements (
  id TEXT PRIMARY KEY,
  title TEXT NOT NULL CHECK(length(title) BETWEEN 3 AND 120),
  message TEXT NOT NULL CHECK(length(message) BETWEEN 3 AND 5000),
  audience TEXT NOT NULL CHECK(audience IN ('all','course')),
  course_id TEXT REFERENCES courses(id) ON DELETE CASCADE,
  status TEXT NOT NULL DEFAULT 'draft' CHECK(status IN ('draft','published','archived')),
  created_by TEXT NOT NULL REFERENCES users(id),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  CHECK((audience='all' AND course_id IS NULL) OR (audience='course' AND course_id IS NOT NULL))
);
CREATE INDEX IF NOT EXISTS idx_announcements_status_created ON announcements(status,created_at DESC);
CREATE INDEX IF NOT EXISTS idx_announcements_course_status ON announcements(course_id,status);
CREATE TABLE IF NOT EXISTS announcement_reads (
  announcement_id TEXT NOT NULL REFERENCES announcements(id) ON DELETE CASCADE,
  student_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  read_at INTEGER NOT NULL,
  PRIMARY KEY(announcement_id,student_id)
);
CREATE INDEX IF NOT EXISTS idx_announcement_reads_student ON announcement_reads(student_id,read_at DESC);
