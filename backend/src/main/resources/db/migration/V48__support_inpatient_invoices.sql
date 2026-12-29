-- 入院の請求（UC-066）
ALTER TABLE invoice ADD COLUMN meal_amount numeric(10, 2) NOT NULL DEFAULT 0 CHECK (meal_amount BETWEEN 0 AND 99999999);
ALTER TABLE invoice ALTER COLUMN meal_amount DROP DEFAULT;
-- 取り消していない請求は、一つのカレンダーに一つだけ
CREATE UNIQUE INDEX ON invoice (cost_calendar_id) WHERE status <> '取消済';
CREATE UNIQUE INDEX ON monthly_burden_amount (cost_calendar_id, insurance_combination_id);
CREATE INDEX ON cost_calendar (year_month);
-- 0 円の請求書を印刷しない設定（BR-191）
ALTER TABLE medical_institution ADD COLUMN skips_zero_invoice boolean NOT NULL DEFAULT false;
ALTER TABLE medical_institution ALTER COLUMN skips_zero_invoice DROP DEFAULT;
