-- Apply only to the dedicated demonstration database.
-- This location is not part of private identity Flyway migrations.

CREATE TABLE demo_admission_gate (
    id SMALLINT PRIMARY KEY,
    CONSTRAINT ck_demo_admission_gate CHECK (id = 1)
);

INSERT INTO demo_admission_gate (id) VALUES (1);

CREATE TABLE demo_sessions (
    workspace_id UUID PRIMARY KEY,
    credential_digest VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT ck_demo_credential_digest
        CHECK (credential_digest ~ '^[a-f0-9]{64}$'),

    CONSTRAINT ck_demo_session_expiration
        CHECK (expires_at = created_at + INTERVAL '30 minutes'),

    CONSTRAINT ck_demo_session_revocation
        CHECK (
            revoked_at IS NULL
            OR (
                revoked_at >= created_at
                AND revoked_at < expires_at
            )
        )
);

CREATE INDEX idx_demo_sessions_active_expiration
    ON demo_sessions (expires_at)
    WHERE revoked_at IS NULL;
