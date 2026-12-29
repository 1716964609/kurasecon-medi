-- DPC の対象病棟かどうか（UC-026、UC-063）
ALTER TABLE ward ADD COLUMN is_dpc boolean NOT NULL DEFAULT false;
ALTER TABLE ward ALTER COLUMN is_dpc DROP DEFAULT;

-- 他医療機関受診から自動で作った摘要。受診の内容が変わったら作り直す（UC-026）
ALTER TABLE receipt_remarks_column ADD COLUMN hospitalization_id bigint REFERENCES hospitalization (id);
CREATE INDEX ON receipt_remarks_column (hospitalization_id);
