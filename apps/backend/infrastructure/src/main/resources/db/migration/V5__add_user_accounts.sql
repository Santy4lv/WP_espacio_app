-- Local username/password accounts table (no email PII required; coexists with Keycloak OIDC).
CREATE TABLE IF NOT EXISTS user_accounts (
    user_id       CHAR(36)     NOT NULL,
    username      VARCHAR(32)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          ENUM('TENANT', 'LANDLORD', 'ADMIN') NOT NULL DEFAULT 'TENANT',
    created_at    TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_user_accounts PRIMARY KEY (user_id),
    CONSTRAINT uq_user_accounts_username UNIQUE (username)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Local username/password accounts for ESPACIO (optional alongside Keycloak OIDC)';
