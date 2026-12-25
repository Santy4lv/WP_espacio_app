DROP TABLE IF EXISTS wallet_transactions;
DROP TABLE IF EXISTS wallet_accounts;

ALTER TABLE escrow_accounts
    MODIFY COLUMN escrow_status ENUM('HELD', 'REFUNDED_100', 'RELEASED', 'DISPUTED', 'VOIDED') NOT NULL DEFAULT 'HELD',
    DROP COLUMN payment_method,
    DROP COLUMN provider,
    DROP COLUMN total_charged_cents,
    DROP COLUMN processing_fee_cents;
