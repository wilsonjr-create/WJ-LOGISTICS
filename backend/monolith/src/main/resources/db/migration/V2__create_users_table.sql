CREATE TABLE users (

    id UUID PRIMARY KEY,

    full_name VARCHAR(150) NOT NULL,

    email VARCHAR(254) NOT NULL,

    password_hash VARCHAR(255) NOT NULL,

    role VARCHAR(30) NOT NULL,

    status VARCHAR(30) NOT NULL
        DEFAULT 'PENDING_VERIFICATION',

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    last_login_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT uk_users_email
        UNIQUE (email),

    CONSTRAINT chk_users_full_name
        CHECK (LENGTH(TRIM(full_name)) > 0),

    CONSTRAINT chk_users_email
        CHECK (
            email = LOWER(TRIM(email))
            AND email ~ '^[^[:space:]@]+@[^[:space:]@]+\.[^[:space:]@]+$'
        ),

    CONSTRAINT chk_users_password_hash
        CHECK (LENGTH(TRIM(password_hash)) > 0),

    CONSTRAINT chk_users_role
        CHECK (
            role IN (
                'ADMIN',
                'MANAGER',
                'DISPATCHER',
                'DRIVER',
                'VIEWER'
            )
        ),

    CONSTRAINT chk_users_status
        CHECK (
            status IN (
                'ACTIVE',
                'INACTIVE',
                'SUSPENDED',
                'PENDING_VERIFICATION'
            )
        ),

    CONSTRAINT chk_users_timestamps
        CHECK (updated_at >= created_at),

    CONSTRAINT chk_users_last_login
        CHECK (
            last_login_at IS NULL
            OR (
                last_login_at >= created_at
                AND last_login_at <= updated_at
            )
        )
);

CREATE INDEX idx_users_role
    ON users (role);

CREATE INDEX idx_users_status
    ON users (status);

CREATE INDEX idx_users_created_at
    ON users (created_at);
