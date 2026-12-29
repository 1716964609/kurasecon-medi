-- 正常範囲を上書きせず、実施した日の範囲で判定する（UC-030 BR-071）。まだ書き込む機能がないので、行はない
ALTER TABLE normal_range ADD COLUMN valid_from date NOT NULL;
ALTER TABLE normal_range ADD COLUMN valid_to date;
ALTER TABLE normal_range ADD CHECK (valid_to >= valid_from);

-- 患者の経過を期間で読む
CREATE INDEX ON measurement_record (patient_id, recorded_at);
CREATE UNIQUE INDEX ON patient_measurement_item_visibility (patient_id, measurement_item_id);
