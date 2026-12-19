PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS course_enrollments (
  id TEXT PRIMARY KEY,
  student_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  course_id TEXT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
  status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active','revoked')),
  granted_by TEXT NOT NULL REFERENCES users(id),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  UNIQUE(student_id, course_id)
);
CREATE INDEX IF NOT EXISTS idx_course_enrollments_student_status ON course_enrollments(student_id,status);
CREATE INDEX IF NOT EXISTS idx_course_enrollments_course_status ON course_enrollments(course_id,status);
