-- 全件を読まずに探すための列と索引（NFR-005）

-- 同姓同名の判定（BR-024）に使う、空白を除いた氏名と読み
ALTER TABLE patient ADD COLUMN name_key text GENERATED ALWAYS AS (translate(name, E' \t\n\r\f\v　', '')) STORED;
ALTER TABLE patient ADD COLUMN kana_key text GENERATED ALWAYS AS (translate(kana, E' \t\n\r\f\v　', '')) STORED;
CREATE INDEX ON patient (medical_institution_id, name_key);
CREATE INDEX ON patient (medical_institution_id, kana_key);

-- 日付で探す表
CREATE INDEX ON session (scheduled_at);
CREATE INDEX ON hospitalization (admitted_on);
CREATE INDEX ON hospitalization (status) WHERE status <> '退院済';
CREATE INDEX ON cost_calendar (year_month);
CREATE INDEX ON clinical_document (patient_id, performed_at);

-- 名称とコードで探すマスター
CREATE INDEX ON facility_medicine (medical_institution_id, name);
CREATE INDEX ON dpc_definition (effective_from);
CREATE INDEX ON coding_check_rule (effective_from);
