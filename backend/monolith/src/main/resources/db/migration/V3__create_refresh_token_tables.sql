CREATE TABLE refresh_token_families (

    id UUID PRIMARY KEY,

    user_id UUID NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,

    revoked_at TIMESTAMP WITH TIME ZONE,

    revocation_reason VARCHAR(30),

    CONSTRAINT fk_refresh_token_families_user
        FOREIGN KEY (user_id)
        REFERENCES users (id)
        ON DELETE RESTRICT,

    CONSTRAINT ck_refresh_token_families_expiration
        CHECK (expires_at > created_at),

    CONSTRAINT ck_refresh_token_families_revocation_pair
        CHECK (
            (revoked_at IS NULL AND revocation_reason IS NULL)
            OR
            (revoked_at IS NOT NULL AND revocation_reason IS NOT NULL)
        ),

    CONSTRAINT ck_refresh_token_families_revocation_timestamp
        CHECK (
            revoked_at IS NULL
            OR revoked_at >= created_at
        ),

    CONSTRAINT ck_refresh_token_families_revocation_reason
        CHECK (
            revocation_reason IS NULL
            OR revocation_reason IN (
                'LOGOUT',
                'TOKEN_REUSE',
                'PASSWORD_CHANGED',
                'ACCOUNT_DISABLED',
                'ADMINISTRATIVE_ACTION',
                'SECURITY_EVENT'
            )
        )
);

CREATE INDEX idx_refresh_token_families_user_id
    ON refresh_token_families (user_id);

CREATE INDEX idx_refresh_token_families_expires_at
    ON refresh_token_families (expires_at);

CREATE INDEX idx_refresh_token_families_unrevoked_user
    ON refresh_token_families (user_id, id)
    WHERE revoked_at IS NULL;


CREATE TABLE refresh_tokens (

    id UUID PRIMARY KEY,

    family_id UUID NOT NULL,

    token_hash VARCHAR(64) NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,

    consumed_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT fk_refresh_tokens_family
        FOREIGN KEY (family_id)
        REFERENCES refresh_token_families (id)
        ON DELETE RESTRICT,

    CONSTRAINT uk_refresh_tokens_token_hash
        UNIQUE (token_hash),

    CONSTRAINT ck_refresh_tokens_hash_format
        CHECK (
            char_length(token_hash) = 64
            AND token_hash ~ '^[a-f0-9]{64}$'
        ),

    CONSTRAINT ck_refresh_tokens_expiration
        CHECK (expires_at > created_at),

    CONSTRAINT ck_refresh_tokens_consumption_timestamp
        CHECK (
            consumed_at IS NULL
            OR (
                consumed_at >= created_at
                AND consumed_at < expires_at
            )
        )
);

CREATE INDEX idx_refresh_tokens_family_id
    ON refresh_tokens (family_id);

CREATE INDEX idx_refresh_tokens_expires_at
    ON refresh_tokens (expires_at);

CREATE UNIQUE INDEX uk_refresh_tokens_unconsumed_family
    ON refresh_tokens (family_id)
    WHERE consumed_at IS NULL;
