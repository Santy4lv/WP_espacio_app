-- ESPACIO Wallet reusable credit ledger and Deuna fee-on-topup columns on escrow_accounts.
ALTER TABLE escrow_accounts
    ADD COLUMN processing_fee_cents BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER deposit_amount_cents,
    ADD COLUMN total_charged_cents BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER processing_fee_cents,
    ADD COLUMN provider VARCHAR(32) NOT NULL DEFAULT 'DEUNA' AFTER escrow_status,
    ADD COLUMN payment_method ENUM('DEUNA_QR', 'DEUNA_PAYMENT_LINK', 'DEUNA_UNIQUE_CODE', 'ESPACIO_WALLET') NOT NULL DEFAULT 'DEUNA_QR' AFTER provider,
    MODIFY COLUMN escrow_status ENUM('PENDING_PAYMENT', 'HELD', 'REFUNDED_100', 'REFUNDED_TO_WALLET', 'RELEASED', 'DISPUTED', 'VOIDED') NOT NULL DEFAULT 'PENDING_PAYMENT';

CREATE TABLE IF NOT EXISTS wallet_accounts (
    tenant_id     CHAR(36)        NOT NULL,
    balance_cents BIGINT UNSIGNED NOT NULL DEFAULT 0,
    currency      CHAR(3)         NOT NULL DEFAULT 'USD',
    updated_at    TIMESTAMP(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_wallet_accounts PRIMARY KEY (tenant_id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Reusable internal attendance credit balances ($0 return fee)';

CREATE TABLE IF NOT EXISTS wallet_transactions (
    transaction_id CHAR(36)    NOT NULL,
    tenant_id      CHAR(36)    NOT NULL,
    tx_type        ENUM('TOP_UP_DEUNA', 'ESCROW_LOCK', 'ESCROW_RETURN', 'BANK_REFUND') NOT NULL,
    amount_cents   BIGINT      NOT NULL,
    fee_cents      BIGINT UNSIGNED NOT NULL DEFAULT 0,
    reference_id   VARCHAR(128) NULL,
    description    VARCHAR(255) NOT NULL,
    created_at     TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_wallet_transactions PRIMARY KEY (transaction_id),
    CONSTRAINT fk_wallet_tx_account FOREIGN KEY (tenant_id)
        REFERENCES wallet_accounts (tenant_id)
        ON UPDATE RESTRICT
        ON DELETE RESTRICT,
    INDEX idx_wallet_tx_tenant_created (tenant_id, created_at)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Audit ledger for ESPACIO Wallet credits and Deuna top-ups';
