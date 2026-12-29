-- 返戻の取り込みと再請求（UC-071）
ALTER TABLE return_file ADD COLUMN processed_month varchar(7) NOT NULL;
ALTER TABLE return_file ADD COLUMN content_hash varchar(64) NOT NULL;
ALTER TABLE return_file ADD COLUMN storage_key varchar(500) NOT NULL;
CREATE UNIQUE INDEX ON return_file (medical_institution_id, content_hash);
CREATE INDEX ON return_file (medical_institution_id, processed_month);

ALTER TABLE uke_file ADD COLUMN return_file_id bigint REFERENCES return_file (id);
CREATE INDEX ON uke_file (return_file_id);

ALTER TABLE return_reason ADD COLUMN receipt_number integer NOT NULL CHECK (receipt_number >= 1);
ALTER TABLE return_reason ADD COLUMN treatment_month varchar(7) NOT NULL;
ALTER TABLE return_reason ADD COLUMN patient_name varchar(100) NOT NULL;
ALTER TABLE return_reason ADD COLUMN code varchar(5);
ALTER TABLE return_reason ADD COLUMN uke_file_id bigint REFERENCES uke_file (id);
CREATE INDEX ON return_reason (uke_file_id);
