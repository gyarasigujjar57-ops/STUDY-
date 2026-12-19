PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS student_invites (
  id TEXT PRIMARY KEY,
  email TEXT NOT NULL COLLATE NOCASE,
  display_name TEXT NOT NULL,
  token_hash TEXT NOT NULL UNIQUE,
  created_by TEXT NOT NULL REFERENCES users(id),
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  used_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_student_invites_email ON student_invites(email);
CREATE INDEX IF NOT EXISTS idx_student_invites_expiry ON student_invites(expires_at);
