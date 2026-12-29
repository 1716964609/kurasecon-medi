-- 実施の記録を取り消した職員（UC-050 の手順 4）
ALTER TABLE administration_record ADD COLUMN canceled_by bigint REFERENCES staff (id);
CREATE INDEX ON administration_record (canceled_by);
