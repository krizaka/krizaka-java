-- Flyway V10 (krizaka-internal#8743): how old a sign-in may be before a person is asked to sign in again to erase
-- their own account. Changed by an administrator (audited); the bounds are RecentSignInPolicy's.
CREATE TABLE IF NOT EXISTS account_settings (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    recent_sign_in_minutes INTEGER NOT NULL CHECK (recent_sign_in_minutes BETWEEN 1 AND 60),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by VARCHAR(255)
);
INSERT INTO account_settings (id, recent_sign_in_minutes) VALUES (1, 10) ON CONFLICT (id) DO NOTHING;
