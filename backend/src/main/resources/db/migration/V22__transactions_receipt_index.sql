-- Receipt list, review and delete all look transactions up by receipt.
CREATE INDEX IF NOT EXISTS idx_transactions_receipt ON transactions(receipt_id) WHERE receipt_id IS NOT NULL;
