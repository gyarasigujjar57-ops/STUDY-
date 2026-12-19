CREATE TABLE IF NOT EXISTS assignments (
 id TEXT PRIMARY KEY,
 title TEXT NOT NULL CHECK(length(title) BETWEEN 3 AND 120),
 instructions TEXT NOT NULL CHECK(length(instructions) BETWEEN 3 AND 5000),
 course_id TEXT REFERENCES courses(id) ON DELETE CASCADE,
 due_at INTEGER,
 status TEXT NOT NULL DEFAULT 'draft' CHECK(status IN ('draft','published','archived')),
 created_by TEXT NOT NULL REFERENCES users(id),
 created_at INTEGER NOT NULL,
 updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_assignments_status_due ON assignments(status,due_at);
CREATE INDEX IF NOT EXISTS idx_assignments_course_status ON assignments(course_id,status);
CREATE TABLE IF NOT EXISTS assignment_submissions (
 id TEXT PRIMARY KEY,
 assignment_id TEXT NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
 student_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 response_text TEXT NOT NULL CHECK(length(response_text) BETWEEN 2 AND 5000),
 submitted_at INTEGER NOT NULL,
 UNIQUE(assignment_id,student_id)
);
CREATE INDEX IF NOT EXISTS idx_assignment_submissions_student ON assignment_submissions(student_id,submitted_at DESC);
