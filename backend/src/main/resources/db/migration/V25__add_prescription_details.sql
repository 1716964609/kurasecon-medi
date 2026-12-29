-- 処方（UC-034）で足りない列
ALTER TABLE medical_institution ADD COLUMN is_refill_enabled boolean NOT NULL DEFAULT false;
ALTER TABLE medical_institution ALTER COLUMN is_refill_enabled DROP DEFAULT;
ALTER TABLE orders ADD COLUMN refill_count integer CHECK (refill_count BETWEEN 1 AND 3);
ALTER TABLE order_rp ADD COLUMN excess_reason varchar(500);
ALTER TABLE order_rp_item ADD COLUMN comment varchar(500);
ALTER TABLE order_rp_item ADD COLUMN is_comment_printed boolean NOT NULL DEFAULT false;
ALTER TABLE order_rp_item ALTER COLUMN is_comment_printed DROP DEFAULT;
ALTER TABLE receipt_remarks_column ADD COLUMN order_id bigint REFERENCES orders (id);
CREATE INDEX ON receipt_remarks_column (order_id);

-- 依頼一覧は、終わっていないオーダーだけを読む（UC-046）
CREATE INDEX ON orders (status) WHERE status IN ('未承認', '未受諾', '準備中', '取消未承認');
CREATE INDEX ON orders (patient_id, start_date);
