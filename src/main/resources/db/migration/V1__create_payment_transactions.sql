CREATE TABLE IF NOT EXISTS payment_transactions (
    transaction_ref VARCHAR(64) PRIMARY KEY,
    amount_vnd BIGINT NOT NULL CHECK (amount_vnd > 0),
    vnp_transaction_no VARCHAR(100),
    table_id INTEGER,
    table_session_id VARCHAR(100),
    paid_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_payment_transactions_paid_at
    ON payment_transactions (paid_at);
