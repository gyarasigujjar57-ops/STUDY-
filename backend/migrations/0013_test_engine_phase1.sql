-- Phase 1 Test Engine: persist attempt mode, review flags and resume position.
ALTER TABLE test_attempts ADD COLUMN attempt_mode TEXT NOT NULL DEFAULT 'exam' CHECK (attempt_mode IN ('exam','practice'));
ALTER TABLE test_attempts ADD COLUMN marked_for_review_json TEXT NOT NULL DEFAULT '[]';
ALTER TABLE test_attempts ADD COLUMN current_question_index INTEGER NOT NULL DEFAULT 0;
