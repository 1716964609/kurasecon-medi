-- レセプトの点検（UC-068）。月の途中で始まる特記事項では、同じ月のレセプトを分ける（BR-198）
ALTER TABLE receipt NO FORCE ROW LEVEL SECURITY;
ALTER TABLE receipt ADD COLUMN period_start date;
ALTER TABLE receipt ADD COLUMN period_end date;
UPDATE receipt SET period_start = to_date(treatment_month || '-01', 'YYYY-MM-DD'), period_end = (to_date(treatment_month || '-01', 'YYYY-MM-DD') + interval '1 month - 1 day')::date;
ALTER TABLE receipt ALTER COLUMN period_start SET NOT NULL;
ALTER TABLE receipt ALTER COLUMN period_end SET NOT NULL;
ALTER TABLE receipt ADD CHECK (period_end >= period_start);
ALTER TABLE receipt FORCE ROW LEVEL SECURITY;
ALTER TABLE receipt ADD COLUMN uke_file_id bigint REFERENCES uke_file (id);
CREATE INDEX ON receipt (uke_file_id);
CREATE INDEX ON receipt (treatment_month);
CREATE INDEX ON receipt (claim_month);
CREATE UNIQUE INDEX ON receipt (patient_id, insurance_combination_id, treatment_month, scope, period_start);
CREATE INDEX ON receipt_special_note (start_date);
