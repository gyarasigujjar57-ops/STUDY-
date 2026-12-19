CREATE TABLE IF NOT EXISTS timetable_entries (
 id TEXT PRIMARY KEY,
 title TEXT NOT NULL CHECK(length(title) BETWEEN 3 AND 120),
 description TEXT NOT NULL DEFAULT '' CHECK(length(description)<=1000),
 day_of_week INTEGER NOT NULL CHECK(day_of_week BETWEEN 1 AND 7),
 start_time TEXT NOT NULL CHECK(length(start_time)=5),
 end_time TEXT NOT NULL CHECK(length(end_time)=5),
 course_id TEXT REFERENCES courses(id) ON DELETE CASCADE,
 created_by TEXT NOT NULL REFERENCES users(id),
 created_at INTEGER NOT NULL,
 updated_at INTEGER NOT NULL,
 CHECK(start_time < end_time)
);
CREATE INDEX IF NOT EXISTS idx_timetable_day_start ON timetable_entries(day_of_week,start_time);
CREATE INDEX IF NOT EXISTS idx_timetable_course_day ON timetable_entries(course_id,day_of_week);
