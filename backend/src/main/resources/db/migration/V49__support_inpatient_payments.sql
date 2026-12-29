-- 入院の一括領収（UC-067）
ALTER TABLE invoice_batch ADD COLUMN payment_method_id bigint REFERENCES payment_method (id);
ALTER TABLE invoice_batch ADD COLUMN paid_at timestamptz;
CREATE INDEX ON invoice_batch (payment_method_id);
-- 未収と過入金の一覧は、請求日の期間で探す
CREATE INDEX ON invoice (issued_on);
