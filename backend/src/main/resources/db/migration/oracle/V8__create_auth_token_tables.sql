-- V8 identity module: JWT revocation and refresh-token storage (ADR-019, DATABASE_ARCHITECTURE.md §3.1).
-- Paired with db/migration/postgresql/V8__create_auth_token_tables.sql (same structure and names).
-- Raw tokens are never stored: refresh tokens only as lower-case hex SHA-256, access tokens only by jti.

-- Incremented on logout-all, password change, disable, lock and role change; every access token
-- carries it as claim "tv" and is rejected when it no longer matches. Existing rows start at 0.
ALTER TABLE app_users ADD (token_version NUMBER(19) DEFAULT 0 NOT NULL);
ALTER TABLE app_users ADD CONSTRAINT ck_app_users_token_version CHECK (token_version >= 0);

-- One row per issued refresh token. family_id groups the rotation chain of one login; a token
-- presented after it was rotated or revoked revokes the whole family (reuse detection).
CREATE TABLE auth_refresh_tokens (
    id                   RAW(16)                   NOT NULL,
    app_user_id          RAW(16)                   NOT NULL,
    family_id            RAW(16)                   NOT NULL,
    token_hash           VARCHAR2(64 CHAR)         NOT NULL,
    issued_at            TIMESTAMP WITH TIME ZONE  NOT NULL,
    expires_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    idle_expires_at      TIMESTAMP WITH TIME ZONE  NOT NULL,
    last_used_at         TIMESTAMP WITH TIME ZONE,
    revoked_at           TIMESTAMP WITH TIME ZONE,
    revoke_reason        VARCHAR2(30 CHAR),
    replaced_by_id       RAW(16),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_auth_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT uk_auth_rt_token_hash UNIQUE (token_hash),
    -- A token is replaced by at most one successor; the unique constraint also indexes the FK.
    CONSTRAINT uk_auth_rt_replaced_by_id UNIQUE (replaced_by_id),
    CONSTRAINT fk_auth_rt_app_user_id FOREIGN KEY (app_user_id) REFERENCES app_users (id),
    CONSTRAINT fk_auth_rt_replaced_by_id FOREIGN KEY (replaced_by_id) REFERENCES auth_refresh_tokens (id),
    CONSTRAINT ck_auth_rt_token_hash CHECK (REGEXP_LIKE(token_hash, '^[0-9a-f]{64}$')),
    CONSTRAINT ck_auth_rt_expiry CHECK (expires_at > issued_at),
    CONSTRAINT ck_auth_rt_idle CHECK (idle_expires_at > issued_at AND idle_expires_at <= expires_at),
    CONSTRAINT ck_auth_rt_reason CHECK (revoke_reason IN ('LOGOUT', 'ROTATED', 'REUSE_DETECTED',
        'PASSWORD_CHANGED', 'USER_DISABLED', 'EXPIRED', 'ADMIN')),
    -- revoked_at and revoke_reason are set together.
    CONSTRAINT ck_auth_rt_revoked CHECK ((revoked_at IS NULL AND revoke_reason IS NULL)
        OR (revoked_at IS NOT NULL AND revoke_reason IS NOT NULL)),
    CONSTRAINT ck_auth_rt_version CHECK (version >= 0)
);

CREATE INDEX ix_auth_rt_app_user_id ON auth_refresh_tokens (app_user_id);
CREATE INDEX ix_auth_rt_family_id ON auth_refresh_tokens (family_id);
CREATE INDEX ix_auth_rt_expires_at ON auth_refresh_tokens (expires_at);

-- Access tokens revoked before their expiry (single logout). Rows past expires_at are purged by a
-- scheduled job: the only delete path, documented exception to append-only.
CREATE TABLE auth_revoked_access_tokens (
    jti                  VARCHAR2(64 CHAR)         NOT NULL,
    app_user_id          RAW(16)                   NOT NULL,
    revoked_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    expires_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    CONSTRAINT pk_auth_revoked_access_tokens PRIMARY KEY (jti),
    CONSTRAINT fk_auth_rat_app_user_id FOREIGN KEY (app_user_id) REFERENCES app_users (id)
);

CREATE INDEX ix_auth_rat_app_user_id ON auth_revoked_access_tokens (app_user_id);
CREATE INDEX ix_auth_rat_expires_at ON auth_revoked_access_tokens (expires_at);
