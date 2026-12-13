-- V1 identity module: application users and analysts (Oracle 19c+ / 23ai).
-- Paired with db/migration/postgresql/V1__create_identity_tables.sql (same structure and names).
-- Type mapping (DATABASE_ARCHITECTURE.md §1): uuid -> RAW(16), varchar -> VARCHAR2(n CHAR),
-- timestamptz -> TIMESTAMP WITH TIME ZONE, boolean -> NUMBER(1) + check, bigint -> NUMBER(19).

CREATE TABLE app_users (
    id                   RAW(16)                   NOT NULL,
    username             VARCHAR2(100 CHAR)        NOT NULL,
    password_hash        VARCHAR2(255 CHAR)        NOT NULL,
    display_name         VARCHAR2(150 CHAR)        NOT NULL,
    role_code            VARCHAR2(30 CHAR)         NOT NULL,
    time_zone            VARCHAR2(64 CHAR)         NOT NULL,
    is_enabled           NUMBER(1)                 NOT NULL,
    is_pwd_change_req    NUMBER(1)                 NOT NULL,
    failed_login_count   NUMBER(10)                NOT NULL,
    locked_until         TIMESTAMP WITH TIME ZONE,
    last_login_at        TIMESTAMP WITH TIME ZONE,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_app_users PRIMARY KEY (id),
    CONSTRAINT uk_app_users_username UNIQUE (username),
    CONSTRAINT ck_app_users_role CHECK (role_code IN ('OWNER', 'ANALYST', 'VIEWER')),
    CONSTRAINT ck_app_users_is_enabled CHECK (is_enabled IN (0, 1)),
    CONSTRAINT ck_app_users_is_pwd_chg CHECK (is_pwd_change_req IN (0, 1)),
    CONSTRAINT ck_app_users_failed_count CHECK (failed_login_count >= 0),
    CONSTRAINT ck_app_users_version CHECK (version >= 0)
);

-- An analyst may exist without a login account (optional 1-1 with app_users).
CREATE TABLE analysts (
    id                   RAW(16)                   NOT NULL,
    app_user_id          RAW(16),
    full_name            VARCHAR2(150 CHAR)        NOT NULL,
    email                VARCHAR2(254 CHAR),
    team_name            VARCHAR2(100 CHAR),
    is_active            NUMBER(1)                 NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_analysts PRIMARY KEY (id),
    -- The unique constraint also indexes the foreign key column.
    CONSTRAINT uk_analysts_app_user_id UNIQUE (app_user_id),
    CONSTRAINT fk_analysts_app_user_id FOREIGN KEY (app_user_id) REFERENCES app_users (id),
    CONSTRAINT ck_analysts_is_active CHECK (is_active IN (0, 1)),
    CONSTRAINT ck_analysts_version CHECK (version >= 0)
);
