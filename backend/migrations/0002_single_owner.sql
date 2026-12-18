CREATE UNIQUE INDEX IF NOT EXISTS idx_single_owner_account
ON users(role) WHERE role = 'owner';
